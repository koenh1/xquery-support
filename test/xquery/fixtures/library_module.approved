(: comment 
  line2
 :)

module namespace utils="http://namespace.com/wkbe/utils";
import module namespace admin = "http://marklogic.com/xdmp/admin" at "/MarkLogic/admin.xqy";
declare namespace x = "http://namespace/x";

declare option xdmp:mapping "false";
declare default function namespace "http://www.w3.org/2005/xpath-functions";
declare variable $utils:default-limit := 10000;

declare private function utils:f($a as xs:int, $b as node()?, $c as element(x:element)*) as xs:int {
  $a + $b + count($c)
};

declare function task:spawn($count-completed as xs:integer, $blocks as object-node()*, $time-limit as xs:double, $delete as xs:boolean, $completed as function(xs:integer, xs:double, xs:integer) as empty-sequence()) as empty-sequence() {
  if (fn:empty($blocks) or $time-limit lt 0.5) then (: then comment :)
    $completed($count-completed, $time-limit, fn:count($blocks))
  else
    let $_ := xdmp:spawn-function(
        function() {
          (: nested comment :)
          let $_ := task:invoke-block(fn:head($blocks), $delete) (: eol comment :)
            return
              task:spawn(
                $count-completed + count(fn:head($blocks)/block),
                fn:tail($blocks),
                $time-limit - xs:dayTimeDuration(xdmp:elapsed-time()) div xs:dayTimeDuration(
                  'PT1S'
                ),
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