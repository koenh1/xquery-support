module namespace map = "http://marklogic.com/xdmp/map";

declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function map:clear($arg1 as map:map) as empty-sequence() external;
declare function map:contains($arg1 as map:map,$arg2 as xs:string) as xs:boolean external;
declare function map:count($arg1 as map:map) as xs:unsignedInt external;
declare function map:delete($arg1 as map:map,$arg2 as xs:string) as empty-sequence() external;
declare function map:entry($arg1 as xs:string,$arg2 as item()*) as map:map external;
declare function map:get($arg1 as map:map,$arg2 as xs:string) as item()* external;
declare function map:keys($arg1 as map:map) as xs:string* external;
declare function map:map([$arg1 as element()]) as map:map external;
declare function map:new([$arg1 as map:map*]) as map:map external;
declare function map:put($arg1 as map:map,$arg2 as xs:string,$arg3 as item()*) as empty-sequence() external;
