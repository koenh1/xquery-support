xquery version "1.0-ml";
declare namespace dp = "docops-publishing";
import module namespace log = "docops-logging" at "/xquery-modules/docops-logging.xqy";
declare private function dp:transform($doc as node()) as node() {
let $result := object-node {
"status": "ok",
"count": count($doc//item),
"items": array-node {
for $item in $doc//item
return object-node {
"id": string($item/@id),
"label": string($item/label)
}
}
}
return $result
};
dp:transform(fn:doc("/input.xml"))
