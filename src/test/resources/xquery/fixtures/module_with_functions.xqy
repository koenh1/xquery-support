xquery version "1.0-ml";
declare namespace ns = "http://example.com";
import module namespace m = "http://example.com/mod"  at "/lib/mod.xqy";
declare function ns:add($a, $b) {
($a + $b)*2
};




declare function ns:greet($name as xs:string, $object as object-node()?, $binary as binary()*) as    xs:string {
    if (empty($object)) then  fn:error((),'no object ' || $name)
else
concat("Hello, ",$name)
};
ns:add(1, s:greet("world"))
