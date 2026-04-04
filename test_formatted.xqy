xquery version "1.0-ml";
module namespace task = "http://wolterskluwer.com/wkbe/utils/task";
import module namespace admin = "http://marklogic.com/xdmp/admin" at "/MarkLogic/admin.xqy";
declare option xdmp:mapping "false";
declare variable $task:default-limit := 10000;
declare variable $task:collection-prefix := '/tasks/';
declare variable $task:task-directory := '/task/';
declare variable $task:log-directory := '/tasks/log/';
declare variable $task:max-threads := admin:taskserver-get-threads(
  admin:get-configuration(),
  admin:group-get-id(admin:get-configuration(), "Default")
) idiv 2;
declare variable $task:max-time-limit := admin:taskserver-get-max-time-limit(
  admin:get-configuration(),
  admin:group-get-id(admin:get-configuration(), "Default")
);
declare function task:task-id($module-path as xs:string, $args as object-node()) as xs:string {
  xdmp:md5(
    concat(
    $module-path,
    string-join(
    for $k in map:keys(xdmp:from-json($args))
    where $k != 'binary'
    order by $k
    return
      xdmp:quote(map:entry($k, map:get(xdmp:from-json($args), $k)))
  )
  )
  )
};
declare function task:schedule($module-path as xs:string, $args as object-node(), $collection as xs:string+, $priority as xs:positiveInteger?, $weight as xs:positiveInteger?, $max-retries as xs:positiveInteger) as xs:string {
  task:schedule($module-path, $args, $collection, $priority, $weight, $max-retries, ())
};
declare function task:schedule($module-path as xs:string, $args as object-node(), $collection as xs:string+, $priority as xs:positiveInteger?, $weight as xs:positiveInteger?, $max-retries as xs:positiveInteger, $precedes as xs:string*) as xs:string {
  if ($collection[not(starts-with(., $task:collection-prefix))]) then
    fn:error((), 'collections should start with ' || $task:collection-prefix)
  else
    let $rec as object-node() := object-node {
        "module-path": $module-path,
        "args": $args,
        "created": fn:current-dateTime(),
        "max-retries": $max-retries,
        "retries": 0,
        "status": "new",
        "precedes": array-node {$precedes}
      }
      let $id as xs:string := task:task-id($module-path, $args)
      let $_ := (xdmp:document-insert(
          concat($task:task-directory, $id),
          document {
          $rec
        },
          xdmp:default-permissions(),
          $collection,
          $priority
        ))
      return
        $id
};
declare function task:execute($module-path as xs:string, $collection as xs:string*, $limit as xs:positiveInteger, $time-limit as xs:positiveInteger) as xs:integer {
  task:execute(
    $module-path,
    $collection,
    function($map as map:map) as xs:boolean {
    fn:true()
  },
    $task:max-threads,
    $limit,
    1,
    $time-limit,
    true()
  )
};
declare function task:execute($module-path as xs:string, $collection as xs:string*, $filter as function(map:map) as xs:boolean, $threads as xs:positiveInteger, $limit as xs:positiveInteger?, $weight-limit as xs:positiveInteger, $time-limit as xs:positiveInteger, $delete as xs:boolean) as xs:integer {
  let $locked as xs:string* := task:active-locks($module-path, $collection)
    let $records as object-node()* := 
      for $record in task:list-impl(
          $collection,
          cts:and-not-query(
          cts:and-query(
          (cts:json-property-value-query('module-path', $module-path), cts:collection-query($collection))
        ),
          cts:or-query(
          (cts:document-query($locked), cts:json-property-value-query('status', ('ok', 'failed')))
        )
        ),
          $filter,
          1,
          ($limit, $task:default-limit)[1],
          true(),
          $time-limit
        )
        let $id := fn:substring-after(base-uri($record), $task:task-directory)
        let $preceded-by as object-node()* := cts:uris(
            (),
            (),
            cts:and-query(
            (cts:directory-query($task:task-directory), cts:json-property-value-query('precedes', $id))
          )
          ) ! document(.)/object-node()
        return
          if (not(fn:empty($preceded-by[status != 'failed']))) then
            xdmp:log(
              'task ' || xdmp:quote($record) || ' delayed until ' || xdmp:quote($preceded-by) || ' completes'
            )
          else
            object-node {
              "module-path": $record/module-path,
              "args": $record/args,
              "uri": base-uri($record),
              "created": $record/created,
              "weight": task:get-weight($record),
              "max-retries": $record/max-retries,
              "retries": $record/retries
            }
    return
      if (fn:empty($records)) then
        0
      else
        let $threadassignment as xs:int* := task:partition($records/weight/data(), (1 to $threads) ! (0))
          let $_ := task:log($module-path, count($records), 0, ())
          let $_ := 
            for $thread in 1 to $threads
              let $blocks as object-node()* := task:create-blocks($records[fn:index-of($threadassignment, $thread)], $weight-limit)
              return
                task:spawn(
                  0,
                  $blocks,
                  $time-limit,
                  $delete,
                  function($count-completed as xs:integer, $time-left as xs:double, $blocks-left as xs:integer) as empty-sequence {
                  if ($count-completed != 0) then
                    task:log($module-path, 0, $count-completed, xdmp:elapsed-time())
                  else
                    ()
                }
                )
          return
            count($records)
};
declare function task:list-completed($module-path as xs:string, $collection as xs:string*, $offset as xs:positiveInteger, $limit as xs:positiveInteger) as object-node()* {
  task:list-impl(
    $collection,
    cts:and-query(
    (cts:json-property-value-query('module-path', $module-path), cts:json-property-value-query('status', 'ok'), cts:collection-query($collection))
  ),
    function($map) {
    true()
  },
    $offset,
    $limit,
    false(),
    0
  )
};
declare function task:list-failed($module-path as xs:string, $collection as xs:string*, $offset as xs:positiveInteger, $limit as xs:positiveInteger) as object-node()* {
  task:list-impl(
    $collection,
    cts:and-query(
    (cts:json-property-value-query('module-path', $module-path), cts:json-property-value-query('status', 'failed*', 'wildcarded'), cts:collection-query($collection))
  ),
    function($map) {
    true()
  },
    $offset,
    $limit,
    false(),
    0
  )
};
declare function task:list($module-path as xs:string, $collection as xs:string*, $filter as function(map:map) as xs:boolean, $offset as xs:positiveInteger?, $limit as xs:positiveInteger?, $lock as xs:boolean) as object-node()* {
  let $locked := 
    if ($lock) then
      task:active-locks($module-path, $collection)
    else
      ()
    return
      task:list-impl(
        $collection,
        cts:and-not-query(
        cts:and-query(
        (cts:json-property-value-query('module-path', $module-path), cts:collection-query($collection))
      ),
        cts:document-query($locked)
      ),
        $filter,
        $offset,
        ($limit, $task:default-limit)[1],
        false(),
        0
      )
};
declare function task:group-by($f as function(item) as xs:string, $list as item*) as map:map {
  fn:fold-left(
    function($a, $b) {
    let $k := $f($b)
      return
        map:new(($a, map:entry($k, (map:get($a, $k), $b))))
  },
    map:new(),
    $list
  )
};
declare function task:summary-report($duration as xs:dayTimeDuration) {
  let $headers := ('module-path', 'scheduled', 'completed', 'duration', 'incomplete', 'failed')
    let $ts := xdmp:request-timestamp() ! xdmp:timestamp-to-wallclock(.) - $duration
    let $now := xdmp:request-timestamp() ! xdmp:timestamp-to-wallclock(.) ! fn:format-dateTime(., '[H01]')
    let $uris := cts:uris((), (), cts:and-query(cts:directory-query($task:log-directory, "infinity")))[xdmp:document-timestamp(.) ge xdmp:wallclock-to-timestamp($ts)]
    let $hours := 
      for $i in distinct-values($uris ! substring(., string-length(.) - 6, 2))
        order by $i
        return
          $i
    let $hours := ($hours[. gt $now], $hours[. le $now])
    let $logs := task:group-by(
        function($a) {
        map:get($a, 'module-path')
      },
        $uris ! map:new((map:entry("path", .), xdmp:from-json(doc(.))))
      )
    let $total-duration := sum(
        map:keys($logs) ! map:get($logs, .) ! map:get(., 'duration') ! xs:dayTimeDuration(.)
      )
    return
      (document {
        <html xmlns="http://www.w3.org/1999/xhtml">
    <head><title>Task Execution Summary Report from {$ts} to {fn:current-dateTime()}</title></head>
    <body>
    <table border="1" padding="0" spacing="0">
      <tr>{for $h in $headers return <th>{if ($h=('module-path','incomplete','failed')) then () else attribute colspan {2}}{$h}</th>}</tr>
      <tr>{for $h in $headers return if ($h=('module-path','incomplete','failed')) then <td/> else (<td/>,<td>total</td>)}</tr>
      {
      for $module-path in map:keys($logs)
      let $i := map:get($logs,$module-path)
      let $j := task:group-by(function($a){map:get($a,'path')!substring(.,string-length(.)-6,2)},$i)
      let $incomplete:=count(cts:uris((),(),cts:and-query((cts:json-property-value-query('module-path', $module-path),cts:directory-query($task:task-directory, "infinity")))))
      let $failed:=count(cts:uris((),(),cts:and-query((cts:json-property-value-query('module-path', $module-path),cts:directory-query($task:task-directory, "infinity"),cts:json-property-value-query('status', 'failed')))))
      let $duration:=sum(map:keys($j)!map:get($j,.)!map:get(.,'duration')!xs:dayTimeDuration(.))
      let $w := xs:int(255-xs:double($duration div $total-duration)*255)
      order by $duration descending
      return <tr>{
      for $h in $headers 
      return switch($h) 
      case 'failed' return <td>{if ($failed gt 0) then attribute style {'background-color:red'} else ()}{$failed}</td>
      case 'incomplete' return <td>{if ($incomplete gt 0) then attribute style {'background-color:orange'} else ()}{$incomplete}</td>
      case 'module-path' return <td style="background-color:rgb({$w},{$w},{$w})">{$module-path}</td>
      default return 
      let $sum := map:keys($j)!map:get($j,.)!map:get(.,$h)
      let $sum := if ($h='duration') then sum($sum!xs:dayTimeDuration(.)) else sum($sum)
      return (<td>{for $hour in $hours
      let $v:=map:get($j,$hour)!map:get(.,$h)
      let $c:=($v!xs:int((255-xs:double(. div $sum)*255)),255)[1]
      return <span title="{$v}" style="border:1px solid black;color:rgb(255,255,255);background-color:rgb({$c},{$c},{$c})">{$hour}</span>}</td>
      ,<td title="total" style="text-align:right">{$sum}</td>)}
      </tr>
      }
    </table>
    {
      for $module-path in fn:distinct-values(xdmp:directory($task:task-directory ,"infinity")/object-node()/module-path)
      where fn:empty(cts:uris((),(),cts:and-query((cts:json-property-value-query('module-path', $module-path),cts:directory-query($task:log-directory,"infinity")))))
      return <p style="background-color:red">no logs for {$module-path}</p>
    }
    </body>
  </html>
      })
};
declare function task:all($map as map:map) as xs:boolean {
  fn:true()
};
declare function task:active-locks($module-path as xs:string, $collection as xs:string*) as xs:string* {
  for $i in cts:uris(
      (),
      (),
      cts:and-query(
      (cts:collection-query($collection), cts:json-property-value-query('module-path', $module-path), cts:locks-fragment-query(cts:directory-query($task:task-directory, "1")))
    )
    )
    where xdmp:document-locks($i)/lock:lock/lock:active-locks/lock:active-lock[lock:timeout = 0 or lock:timestamp + lock:timeout ge xdmp:wallclock-to-timestamp(current-dateTime()) idiv 10000000]
    return
      $i
};
declare function task:log($module-path as xs:string, $scheduled as xs:int, $completed as xs:int, $duration as xs:dayTimeDuration?) {
  xdmp:spawn-function(
    function() {
    let $path := $task:log-directory || replace($module-path, '^/', '') ! replace(., '.xqy$', '') || '-' || fn:format-dateTime(fn:current-dateTime(), "[Y01][M01][D01][H01]") || '.json'
      let $doc := doc($path)/object-node()
      let $update := 
        if (fn:empty($doc)) then
          object-node {
            "module-path": $module-path,
            "scheduled": $scheduled,
            "completed": $completed,
            "duration": ($duration, xs:dayTimeDuration('PT0S'))[1]
          }
        else
          object-node {
            "module-path": $module-path,
            "scheduled": $doc/scheduled + $scheduled,
            "completed": $doc/completed + $completed,
            "duration": xs:dayTimeDuration($doc/duration) + ($duration, xs:dayTimeDuration('PT0S'))[1]
          }
      return
        xdmp:document-insert($path, $update)
  },
    <options xmlns="xdmp:eval"><transaction-mode>update-auto-commit</transaction-mode></options>
  )
};
declare function task:inactive-locks($module-path as xs:string, $collection as xs:string*) as xs:string* {
  for $i in cts:uris(
      (),
      (),
      cts:and-query(
      (cts:collection-query($collection), cts:json-property-value-query('module-path', $module-path), cts:locks-fragment-query(cts:directory-query($task:task-directory, "1")))
    )
    )
    where xdmp:document-locks($i)/lock:lock/lock:active-locks/lock:active-lock[lock:timeout != 0 and lock:timestamp + lock:timeout lt xdmp:wallclock-to-timestamp(fn:current-dateTime()) idiv 10000000]
    return
      $i
};
declare function task:get-args($record as object-node()) as map:map {
  if ($record/args/data() instance of map:map) then
    $record/args/data()
  else
    map:map(xdmp:unquote($record/args/data())/*)
};
declare function task:get-weight($record as object-node()) as xs:positiveInteger {
  1
};
declare function task:partition($w as xs:int*, $sums as xs:int+) as xs:int* {
  if (count($sums) = 1) then
    for $i in $w
      return
        1
  else
    if (fn:empty($w)) then
      ()
    else
      let $min := fn:min($sums)
        let $o := fn:index-of($sums, $min)
        return
          ($o, task:partition(
            $w[count($o) + 1 to last()],
            for $s at $$i in $sums
            return
              if ($i = $o) then
                $s + $w[$i]
              else
                $s
          ))
};
declare function task:partition-block($w as xs:positiveInteger*, $max as xs:positiveInteger, $partitionsum as xs:integer, $partition as xs:positiveInteger) as xs:positiveInteger* {
  if (fn:empty($w)) then
    ()
  else
    if ($partitionsum = 0 and fn:head($w) ge $max) then
      ($partition, task:partition-block(fn:tail($w), $max, 0, $partition + 1))
    else
      if ($partitionsum + fn:head($w) gt $max) then
        ($partition + 1, task:partition-block(fn:tail($w), $max, fn:head($w), $partition + 1))
      else
        ($partition, task:partition-block(fn:tail($w), $max, $partitionsum + fn:head($w), $partition))
};
declare function task:list-impl($collection as xs:string*, $q as cts:query, $filter as function(map:map) as xs:boolean, $offset as xs:positiveInteger, $limit as xs:positiveInteger, $lock as xs:boolean, $timeout as xs:integer) as object-node()* {
  let $docs as node()* := cts:search(fn:collection($collection), $q)[$offset to $offset + $limit - 1]
    let $matchdocs as node()* := 
      for $i in $docs
        where $filter(task:get-args($i/object-node()))
        return
          $i
    let $lockeddocs as node()* := 
      for $i in $matchdocs
        return
          if ($lock) then
            try {
              (xdmp:lock-acquire(base-uri($i), "exclusive", "0", (), $timeout), $i)
            } catch ($ex){
              ()
            }
          else
            $i
    let $next as node()* := 
      if (fn:exists($docs) and count($lockeddocs) lt $limit) then
        task:list-impl($collection, $q, $filter, $offset + $limit, $limit - count($lockeddocs), $lock, $timeout)
      else
        ()
    return
      ($lockeddocs/object-node(), $next)
};
declare function task:reset-locks($module-path as xs:string, $collection as xs:string*) as empty-sequence {
  for $i in task:inactive-locks($module-path, $collection)
    return
      xdmp:lock-release($i)
};
declare function task:update($uri as xs:string, $duration as xs:dayTimeDuration, $result as item*, $created as xs:dateTime, $max-retries as xs:positiveInteger, $retries as xs:positiveInteger) as empty-sequence {
  let $record as object-node() := doc($uri)/object-node()
    let $status as xs:string := 
      if ($result instance of element(error:error)) then
        if ($record/created ! xs:dateTime(.) gt $created) then
          "failedRetry"
        else
          $retries ge $max-retriesfn:true()"failed"fn:false()"failedRetry""failedRetry"
      else
        "ok"
    let $result as item := 
      if (fn:empty($result)) then
        {}
      else
        xdmp:quote($result)
    let $update as object-node() := object-node {
        "result": $result,
        "status": $status,
        "completed": fn:current-dateTime(),
        "elapsed": $duration,
        "retries": $retries
      }
    let $_ := 
      for $node in $update/*
        let $n := $record/*[name(.) = name($node)]
        return
          try {
            if (fn:exists($n)) then
              xdmp:node-replace($n, $node)
            else
              xdmp:node-insert-child($record, $node)
          } catch ($x){
            xdmp:log($x)
          }
    return
      try {
        xdmp:lock-release(base-uri($record))
      } catch ($ex){
      }
};
declare function task:create-blocks($records as object-node()*, $max-weight as xs:positiveInteger) as object-node()* {
  let $assignments := task:partition-block($records/weight/data(), $max-weight, 0, 1)
    let $map := map:new(
        for $r at $$pos in $records
        return
          map:entry(xs:string($pos), $r)
      )
    return
      for $i in (1 to max($assignments))
        return
          object-node {
            "block": array-node {fn:index-of($assignments, $i) ! map:get($map, xs:string(.))}
          }
};
declare function task:invoke-block($block as object-node(), $delete as xs:boolean) as empty-sequence {
  try {
    for $record in $block/block
      let $uri as xs:string := $record/uri/data()
      let $module-path as xs:string := $record/module-path/data()
      let $max-retries as xs:positiveInteger := $record/max-retries/data()
      let $created as xs:dateTime := $record/created/xs:dateTime(.)
      let $retries as xs:integer := xs:integer($record/retries/data())
      let $tm1 as xs:dayTimeDuration := xdmp:elapsed-time()
      let $r as item* := try {
          if ($retries lt $max-retries) then
            xdmp:invoke($module-path, task:get-args($record))
          else
            ()
        } catch ($e){
          $e
        }
      return
        if ($delete and not($r instance of element(error:error))) then
          if (doc($uri)/object-node()/created ! xs:dateTime(.) gt $created) then
            xdmp:log('not overwriting ' || $uri)
          else
            xdmp:document-delete($uri)
        else
          let $retries := $retries + 1
            return
              task:update($uri, xdmp:elapsed-time() - $tm1, $r, $created, $max-retries, $retries)
  } catch ($ex){
    xdmp:log(("Exception in invoke-block", $ex)), 
    for $uri in $block/block/uri/data()
      return
        try {
          xdmp:lock-release($uri)
        } catch ($ex){
        }
  }
};
declare function task:spawn($count-completed as xs:integer, $blocks as object-node()*, $time-limit as xs:double, $delete as xs:boolean, $completed as function(xs:integer, xs:double, xs:integer) as empty-sequence) as empty-sequence {
  if (fn:empty($blocks) or $time-limit lt 0.5) then
    $completed($count-completed, $time-limit, fn:count($blocks))
  else
    let $_ := xdmp:spawn-function(
        function() {
        let $_ := task:invoke-block(fn:head($blocks), $delete)
          return
            task:spawn(
              $count-completed + count(fn:head($blocks)/block),
              fn:tail($blocks),
              $time-limit - xs:dayTimeDuration(xdmp:elapsed-time()) div xs:dayTimeDuration('PT1S'),
              $delete,
              $completed
            )
      },
        <options xmlns="xdmp:eval">
          <time-limit>{fn:min(($task:max-time-limit,fn:round($time-limit)))}</time-limit>
          <transaction-mode>update-auto-commit</transaction-mode>
        </options>
      )
      return
        ()
};
