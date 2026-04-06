module namespace ooxml = "http://marklogic.com/openxml";

declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function ooxml:list-length-error() as item()* external;
declare function ooxml:package-parts-insert() as empty-sequence() external;
declare function ooxml:package-parts() as node()* external;
declare function ooxml:package-uris() as xs:string* external;
declare function ooxml:validate-directory() as xs:string external;
declare function ooxml:validate-list-length-equal-2() as xs:string external;
declare function ooxml:validate-list-length-equal-strings() as xs:boolean external;
declare function ooxml:validate-list-length-equal() as xs:boolean external;
