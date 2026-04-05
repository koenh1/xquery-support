xquery version "3.0";
module namespace fn = "http://www.w3.org/2005/xpath-functions";

(: catalog file: function signatures with MarkLogic optional-arg syntax :)

declare function fn:string($arg as xs:anyAtomicType?) as xs:string external;

declare function fn:substring(
  $sourceString as xs:string?,
  $start        as xs:double,
  [$length      as xs:double])
  as xs:string external;

declare function fn:concat(
  $arg1 as xs:anyAtomicType?,
  $arg2 as xs:anyAtomicType?,
  [$arg3 as xs:anyAtomicType?])
  as xs:string external;
