module namespace prof = "http://marklogic.com/xdmp/profile";

declare namespace map="http://marklogic.com/xdmp/map";
declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function prof:allowed($arg1 as xs:unsignedLong) as xs:boolean external;
declare function prof:disable($arg1 as xs:unsignedLong) as empty-sequence() external;
declare function prof:enable($arg1 as xs:unsignedLong) as empty-sequence() external;
declare function prof:eval($arg1 as xs:string,[$arg2 as item()*],[$arg3 as (element()|map:map)?]) as item()* external;
declare function prof:invoke($arg1 as xs:string,[$arg2 as item()*],[$arg3 as (element()|map:map)?]) as item()* external;
declare function prof:report($arg1 as xs:unsignedLong) as element()? external;
declare function prof:reset($arg1 as xs:unsignedLong) as empty-sequence() external;
declare function prof:value($arg1 as xs:string) as item()* external;
declare function prof:xslt-eval($arg1 as node(),[$arg2 as node()?],[$arg3 as map:map?],[$arg4 as (element()|map:map)?]) as item()* external;
declare function prof:xslt-invoke($arg1 as xs:string,[$arg2 as node()?],[$arg3 as map:map?],[$arg4 as (element()|map:map)?]) as item()* external;
