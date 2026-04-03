try {
let $result:=fn:doc("/does/not/exist.xml")
return $result
} catch (. $e.  ) {
concat("Error: ", $e/error:format-string)
}
