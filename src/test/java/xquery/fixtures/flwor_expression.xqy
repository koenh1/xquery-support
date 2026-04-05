for $x in (1,2,  3)
let $y := $x * 2
where $y > 2
order by $y descending
return $y
