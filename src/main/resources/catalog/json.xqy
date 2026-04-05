module namespace json = "http://marklogic.com/xdmp/json";

declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function json:array-pop($arg1 as json:array) as item()* external;
declare function json:array-push($arg1 as json:array,$arg2 as item()*) as empty-sequence() external;
declare function json:array-resize($arg1 as json:array,$arg2 as xs:numeric,[$arg3 as item()?]) as empty-sequence() external;
declare function json:array-size($arg1 as json:array?) as xs:unsignedLong? external;
declare function json:array-values($arg1 as json:array,[$arg2 as xs:boolean?]) as item()* external;
declare function json:array([$arg1 as element()]) as json:array external;
declare function json:null() as empty-sequence() external;
declare function json:object-define([$arg1 as xs:string*]) as json:object external;
declare function json:object([$arg1 as element()]) as json:object external;
declare function json:set-item-at($arg1 as json:array,$arg2 as xs:numeric,$arg3 as item()*) as empty-sequence() external;
declare function json:subarray($arg1 as json:array,$arg2 as xs:numeric,[$arg3 as xs:numeric]) as json:array external;
declare function json:to-array([$arg1 as item()*],[$arg2 as xs:numeric?],[$arg3 as item()?]) as json:array external;
declare function json:unquotedString($arg1 as xs:anyAtomicType?) as json:unquotedString? external;
