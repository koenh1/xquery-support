module namespace sc = "http://marklogic.com/xdmp/schema-components";

declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function sc:annotations([$arg1 as schema-component()]) as element()* external;
declare function sc:attribute-decl([$arg1 as item()]) as attribute-decl()? external;
declare function sc:attributes([$arg1 as schema-component()]) as attribute-decl()* external;
declare function sc:canonical-path([$arg1 as schema-component()]) as xs:string? external;
declare function sc:complex-type([$arg1 as item()]) as complex-type()? external;
declare function sc:component-property($arg1 as xs:string,[$arg2 as schema-component()]) as item()* external;
declare function sc:element-decl([$arg1 as item()]) as element-decl()? external;
declare function sc:facets([$arg1 as schema-component()]) as schema-facet()* external;
declare function sc:function-parameter-type([$arg1 as function(*)],[$arg2 as xs:integer?]) as schema-type()? external;
declare function sc:function-return-type([$arg1 as function(*)]) as schema-type() external;
declare function sc:name([$arg1 as schema-component()]) as xs:QName? external;
declare function sc:particles([$arg1 as schema-component()]) as schema-particle()* external;
declare function sc:schema-from-path($arg1 as xs:string,[$arg2 as xs:string]) as schema-root()? external;
declare function sc:schema([$arg1 as item()]) as schema-root()? external;
declare function sc:simple-type([$arg1 as item()]) as simple-type()? external;
declare function sc:type-apply($arg1 as schema-type(),$arg2 as item()) as item()* external;
declare function sc:type-named($arg1 as xs:QName) as schema-type() external;
declare function sc:type([$arg1 as item()]) as schema-type()? external;
