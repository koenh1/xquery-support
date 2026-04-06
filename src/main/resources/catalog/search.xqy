module namespace search = "http://marklogic.com/appservices/search";

declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function search:check-options() as element(search:report)* external;
declare function search:estimate() as xs:unsignedLong external;
declare function search:get-default-options() as element(search:options) external;
declare function search:parse($query as xs:string, [$options as element(search:options)?], [$defaultConstraint as xs:string?]) as item()? external;
declare function search:remove-constraint() as xs:string? external;
declare function search:resolve-nodes() as node()* external;
declare function search:resolve() as node()* external;
declare function search:search() as node()* external;
declare function search:snippet($result as node(), $query as item(), [$options as element(search:options)?]) as element(search:snippet) external;
declare function search:suggest($partial as xs:string, [$options as element(search:options)?], [$limit as xs:integer?]) as xs:string* external;
declare function search:unparse() as xs:string+ external;
declare function search:values() as element(search:values-response) external;
