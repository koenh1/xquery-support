declare function local:fibonacci($n as xs:integer) as xs:integer {
if ($n <= 1) then $n
else local:fibonacci($n - 1) + local:fibonacci($n - 2)
};
declare function local:format-result($n, $result) {
<result n="{$n}">{$result}</result>
};
for $n in (1 to 10)
let $fib := local:fibonacci($n)
return local:format-result($n, $fib)
