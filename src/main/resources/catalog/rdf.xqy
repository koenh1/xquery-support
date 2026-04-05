module namespace rdf = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";

declare namespace xs="http://www.w3.org/2001/XMLSchema";

declare function rdf:langString-language($arg1 as rdf:langString) as xs:string external;
declare function rdf:langString($arg1 as xs:anyAtomicType?) as rdf:langString? external;
declare function rdf:langString($arg1 as xs:string,$arg2 as xs:string) as rdf:langString external;
