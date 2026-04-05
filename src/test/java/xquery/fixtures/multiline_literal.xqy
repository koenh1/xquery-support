if (1=1) then () else
xdmp:eval('
        import module namespace process-feedback="process-feedback" at "/lib/xquery/etl/ga-cdc-feedback/process-feedback.xqy";
        declare namespace trgr="http://marklogic.com/xdmp/triggers";
        declare variable $trgr:uri as xs:string external;
        declare option xdmp:transaction-mode "update";

        process-feedback:process-message($trgr:uri)',
    (xs:QName('trgr:uri'),$trgr:uri),
    <options xmlns="xdmp:eval">
        <root>/</root>
        <transaction-mode>update-auto-commit</transaction-mode>
        <modules>{xdmp:database("ContentAPI-modules")}</modules>
        <database>{xdmp:database("publication")}</database>
    </options>
)