let $doc := <root><items>{
for $i in (1 to 10)
return <item id="{$i}">{concat("Item ", string($i))}</item>
}</items></root>
return $doc//item[@id > 5]
