xquery version "1.0-ml";
declare namespace ns = "http://example.com";
import module namespace m = "http://example.com/mod".  at "/lib/mod.xqy";
declare function ns:add($a, $b) {
$a + $b
};





declare function ns:greet($name as xs:string) as    xs:string {
concat("Hello, ",$name)
};
ns:add(1, s:greet("world"))
