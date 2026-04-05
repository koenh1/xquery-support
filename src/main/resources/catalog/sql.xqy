module namespace sql = "http://marklogic.com/xdmp/sql";

declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function sql:genericDateTime($arg1 as xs:anyAtomicType?) as sql:genericDateTime? external;
