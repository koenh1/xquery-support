module namespace temporal = "http://marklogic.com/xdmp/temporal";

declare namespace map="http://marklogic.com/xdmp/map";
declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function temporal:advance-lsqt($arg1 as xs:string,[$arg2 as xs:long]) as xs:dateTime external;
declare function temporal:document-delete($arg1 as xs:string,$arg2 as xs:string) as empty-sequence() external;
declare function temporal:document-insert($arg1 as xs:string,$arg2 as xs:string,$arg3 as node(),[$arg4 as (element()|map:map)*],[$arg5 as xs:string*],[$arg6 as xs:int?],[$arg7 as xs:unsignedLong*]) as empty-sequence() external;
declare function temporal:document-load($arg1 as xs:string,$arg2 as xs:string,[$arg3 as (element()|map:map)?]) as empty-sequence() external;
declare function temporal:document-period($arg1 as xs:string,$arg2 as xs:string,$arg3 as node()) as xs:dateTime* external;
declare function temporal:get-lsqt-automation-lag($arg1 as xs:string) as xs:long external;
declare function temporal:get-lsqt-automation-period($arg1 as xs:string) as xs:long external;
declare function temporal:get-lsqt-automation($arg1 as xs:string) as xs:boolean external;
declare function temporal:get-lsqt($arg1 as xs:string) as xs:dateTime external;
declare function temporal:get-use-lsqt($arg1 as xs:string) as xs:boolean external;
declare function temporal:set-lsqt-automation($arg1 as xs:string,$arg2 as xs:boolean,[$arg3 as xs:unsignedInt],[$arg4 as xs:unsignedInt]) as empty-sequence() external;
declare function temporal:set-use-lsqt($arg1 as xs:string,$arg2 as xs:boolean) as empty-sequence() external;
declare function temporal:statement-get-system-time() as xs:dateTime? external;
declare function temporal:statement-set-system-time($arg1 as xs:dateTime) as empty-sequence() external;
