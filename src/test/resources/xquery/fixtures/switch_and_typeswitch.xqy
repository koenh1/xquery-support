declare function local:print($node as node(), $highlight as node()*, $namespaces as item()*) as item() {
    typeswitch ($node)
        case text() | comment() return $node
        case attribute() return local:attribute($node, $highlight, $namespaces)
        case element() return local:element($node, $highlight, $namespaces)
        case document-node() return local:print($node/*, $highlight, $namespaces)
        default return (
            if ( xdmp:node-kind($node) = "namespace") then (
                local:namespace($node)
            ) else ()
        )

};

declare function local:switch($val as xs:integer) as xs:string {
    switch ($val)
        case 1 | 2 return "one"
        case 3 return "two"
        default return "other"
};

local:switch(0)
