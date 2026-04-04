(: comment 
  line2
 :)

module namespace utils="http://namespace.com/wkbe/utils";
import module namespace admin = "http://marklogic.com/xdmp/admin" at "/MarkLogic/admin.xqy";
declare namespace x = "http://namespace/x";

declare option xdmp:mapping "false";
declare variable $utils:default-limit := 10000;

declare private function utils:f($a as xs:int, $b as node()?, $c as element(x:element)*) as xs:int {
  $a + $b + count($c)
};

