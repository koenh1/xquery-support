<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
  version="2.0" xmlns:g="http://www.w3.org/2001/03/XPath/grammar"
  xmlns:xs="http://www.w3.org/2001/XMLSchema"
  xmlns:xdmp="http://marklogic.com/xdmp"
  xmlns:fn="http://www.w3.org/2005/xpath-functions">


<!-- 
	TODO see http://www2005.org/cdrom/docs/p682.pdf
-->
<xsl:param name="xmlfilename"/>
<xsl:param name="xmlfiledir"/>
<xsl:output method="text"/>

<xsl:template match="/xsl:stylesheet">
<xsl:text>
xquery version "1.0-ml";
module namespace x="</xsl:text><xsl:value-of select="concat('http://',$xmlfiledir,'/',$xmlfilename)"/><xsl:text>";&#10;</xsl:text>

	<xsl:for-each select="namespace::*">
		<xsl:choose>
			<xsl:when test="name()!=''">
				<xsl:text>declare namespace </xsl:text>
				<xsl:value-of select="name(.)"/>
				<xsl:text> = "</xsl:text>
				<xsl:value-of select="."/>
				<xsl:text>";&#10;</xsl:text>
			</xsl:when>
			<xsl:when test=".!=''">
				<xsl:text>declare default element namespace "</xsl:text>
				<xsl:value-of select="."/>
				<xsl:text>";&#10;</xsl:text>
			</xsl:when>
		</xsl:choose>
	</xsl:for-each>
	<xsl:apply-templates select="xdmp:import-module"/>
	
	<!--xsl:text>declare variable $doc as document-node() external;&#10;</xsl:text-->

	<xsl:apply-templates select="xsl:variable|xsl:param"/>
	<xsl:variable name="pattern">
		<xsl:for-each select="xdmp:import-module">
			<xsl:variable name="ns" select="@namespace"/>
			<xsl:if test="position()!=1">
				<xsl:text>|</xsl:text>
			</xsl:if>
			<xsl:variable name="n" select="name((//namespace::*[.=$ns])[1])"/>
			<xsl:value-of select="concat(translate($n,'-','.'),':[a-z0-9A-Z_-]+[(]')"/>
		</xsl:for-each>
	</xsl:variable>
	<xsl:text>declare function x:main($doc as element()) as node()* {&#10;</xsl:text>
	<xsl:choose>
		<xsl:when test="$pattern!=''">
			<xsl:variable name="c">
			<xsl:for-each select="(.//@select|.//@test)[translate(.,':','')!=.][translate(.,'(','')!=.]">
				<xsl:if test="fn:matches(.,concat('.*(',$pattern,').*'))">
					<xsl:text>let $_:=</xsl:text>
					<xsl:value-of select="."/>
					<xsl:text>&#10;</xsl:text>
				</xsl:if>
			</xsl:for-each>
			</xsl:variable>
			<xsl:choose>
				<xsl:when test="$c!=''">
					<xsl:value-of select="$c"/>
					<xsl:text>return &lt;result/&gt;&#10;};&#10;</xsl:text>		
				</xsl:when>
				<xsl:otherwise>
					<xsl:text>&lt;result/&gt;&#10;};&#10;</xsl:text>		
				</xsl:otherwise>
			</xsl:choose>
		</xsl:when>
		<xsl:otherwise>
			<xsl:text>&lt;result/&gt;&#10;};&#10;</xsl:text>		
		</xsl:otherwise>
	</xsl:choose>
</xsl:template>
<xsl:template match="xsl:stylesheet/xdmp:import-module">
<xsl:text>import module namespace </xsl:text>
<xsl:variable name="ns" select="@namespace"/>
<xsl:value-of select="name((//namespace::*[.=$ns])[1])"/>
<xsl:text> = "</xsl:text>
<xsl:value-of select="$ns"/>
<xsl:text>" at "</xsl:text>
<xsl:value-of select="@href"/>
<xsl:text>";&#10;</xsl:text>
</xsl:template>

<xsl:template match="xsl:stylesheet/xsl:variable|xsl:stylesheet/xsl:param">
	<xsl:text>declare variable $</xsl:text>
	<xsl:value-of select="@name"/>
	<xsl:text> as </xsl:text>
	<xsl:choose>
		<xsl:when test="@as">
			<xsl:value-of select="@as"/>
		</xsl:when>
		<xsl:when test="xsl:choose">
			<xsl:text>item()*</xsl:text>
		</xsl:when>
		<xsl:when test="count(*)=1">
			<xsl:text>element()</xsl:text>
		</xsl:when>
		<xsl:when test="*">
			<xsl:text>element()*</xsl:text>
		</xsl:when>
		<xsl:otherwise>
			<xsl:text>xs:string</xsl:text>
		</xsl:otherwise>
	</xsl:choose>
	<xsl:if test="self::xsl:param">
		<xsl:text> external</xsl:text>
	</xsl:if>
	<xsl:choose>
		<xsl:when test="@select">
			<xsl:text>:=</xsl:text>
			<xsl:value-of select="@select"/>
		</xsl:when>
		<xsl:when test="xsl:choose">
			<xsl:text>:=</xsl:text>
			<xsl:apply-templates/>
		</xsl:when>
		<xsl:when test="count(*)=1">
			<xsl:text>:=</xsl:text>
			<xsl:apply-templates mode="copy"/>
		</xsl:when>
		<xsl:when test="*">
			<xsl:text>:=(</xsl:text>
			<xsl:for-each select="*">
				<xsl:if test="position()!=1">
					<xsl:text>, </xsl:text>
				</xsl:if>
				<xsl:apply-templates select="." mode="copy"/>
			</xsl:for-each>
			<xsl:text>)</xsl:text>
		</xsl:when>
		<xsl:when test=".!=''">
			<xsl:text>:=</xsl:text>
			<xsl:apply-templates mode="string"/>
		</xsl:when>
	</xsl:choose>
	<xsl:text>;&#10;</xsl:text>
</xsl:template>

<xsl:template match="xsl:template"/>

<xsl:template match="xsl:choose">
	<xsl:apply-templates/>
	<xsl:if test="not(xsl:otherwise)">
		<xsl:text> else ()</xsl:text>
	</xsl:if>
</xsl:template>
<xsl:variable name="quot">"</xsl:variable>
<xsl:variable name="apos">'</xsl:variable>

<xsl:template match="text()"/>

<xsl:template name="encode">
	<xsl:param name="s" as="xs:string"/>
	<xsl:param name="esc" as="xs:string"/>
	<xsl:variable name="c" select="substring($s,1,1)"/>
	<xsl:choose>
		<xsl:when test="$s=''"/>
		<xsl:when test="$c=$esc and $esc=$apos">
			<xsl:text>&amp;apos;</xsl:text>
		</xsl:when>
		<xsl:when test="$c='&lt;'">
			<xsl:text>&amp;lt;</xsl:text>
		</xsl:when>
		<xsl:when test="$c='&gt;'">
			<xsl:text>&amp;gt;</xsl:text>
		</xsl:when>
		<xsl:when test="$c='&amp;'">
			<xsl:text>&amp;amp;</xsl:text>
		</xsl:when>
		<xsl:when test="$c='&quot;'">
			<xsl:text>&amp;quot;</xsl:text>
		</xsl:when>
		<xsl:otherwise>
			<xsl:value-of select="$c"/>
		</xsl:otherwise>
	</xsl:choose>
	<xsl:if test="string-length($s)!=0">
		<xsl:call-template name="encode">
			<xsl:with-param name="s" select="substring($s,2)"/>
			<xsl:with-param name="esc" select="$esc"/>
		</xsl:call-template>
	</xsl:if>
</xsl:template>

<xsl:template match="xsl:when//text()|xsl:otherwise//text()|xsl:param/text()|xsl:variable/text()|xsl:param/@select|xsl:variable/@select" mode="string">
	<xsl:choose>
		<xsl:when test="not(contains(.,$quot))">
			<xsl:text>"</xsl:text>
			<xsl:call-template name="encode">
				<xsl:with-param name="s" select="."/>
				<xsl:with-param name="esc" select="$quot"/>
			</xsl:call-template>
			<xsl:text>"</xsl:text>
		</xsl:when>
		<xsl:when test="not(contains(.,$apos))">
			<xsl:text>'</xsl:text>
			<xsl:call-template name="encode">
				<xsl:with-param name="s" select="."/>
				<xsl:with-param name="esc" select="$apos"/>
			</xsl:call-template>
			<xsl:text>'</xsl:text>
		</xsl:when>
		<xsl:otherwise>
			<xsl:text>'</xsl:text>
			<xsl:call-template name="encode">
				<xsl:with-param name="s" select="."/>
				<xsl:with-param name="esc" select="$apos"/>
			</xsl:call-template>
			<xsl:text>'</xsl:text>
		</xsl:otherwise>
	</xsl:choose>
</xsl:template>

<xsl:template match="xsl:when">
	<xsl:if test="preceding-sibling::xsl:when">
		<xsl:text> else </xsl:text>
	</xsl:if>
	<xsl:text>if (</xsl:text>
	<xsl:value-of select="@test"/>
	<xsl:text>) then&#10;</xsl:text>
	<xsl:choose>
		<xsl:when test="*">
			<xsl:apply-templates select="*" mode="copy"/>
		</xsl:when>
		<xsl:otherwise>
			<xsl:apply-templates select="text()" mode="string"/>
		</xsl:otherwise>
	</xsl:choose>
</xsl:template>
<xsl:template match="xsl:otherwise">
	<xsl:text> else&#10;</xsl:text>
	<xsl:choose>
		<xsl:when test="*">
			<xsl:apply-templates select="*" mode="copy"/>
		</xsl:when>
		<xsl:otherwise>
			<xsl:apply-templates select="text()" mode="string"/>
		</xsl:otherwise>
	</xsl:choose>
</xsl:template>



<xsl:template match="text()" mode="copy">
	<xsl:value-of select="."/>
</xsl:template>

<xsl:template match="*" mode="copy">
	<xsl:text>&lt;</xsl:text>
	<xsl:value-of select="name()"/>
	<xsl:for-each select="@*">
		<xsl:text> </xsl:text>
		<xsl:value-of select="name()"/>
		<xsl:text>="</xsl:text>
		<xsl:value-of select="."/>
		<xsl:text>"</xsl:text>
	</xsl:for-each>
	<xsl:text>&gt;</xsl:text>
	<xsl:apply-templates mode="copy"/>
	<xsl:text>&lt;/</xsl:text>
	<xsl:value-of select="name()"/>
	<xsl:text>&gt;</xsl:text>
</xsl:template>

<!--

<xsl:param name="apos"><xsl:text>'</xsl:text></xsl:param>



<xsl:template match="xsl:template" mode="name">
	<xsl:choose>
		<xsl:when test="@name">
			<xsl:value-of select="@name"/>
		</xsl:when>
		<xsl:when test="@match">
			<xsl:call-template name="match-name">
				<xsl:with-param name="s" select="@match"/>
			</xsl:call-template>
		</xsl:when>
	</xsl:choose>
	<xsl:if test="@mode">
		<xsl:value-of select="concat('_',@mode)"/>
	</xsl:if>
</xsl:template>

<xsl:template match="xsl:template">
	<xsl:text>declare function x:</xsl:text>
	<xsl:apply-templates select="." mode="name"/>
	<xsl:text>($doc as node()</xsl:text>
	<xsl:text>) as node()* {&#10;</xsl:text>
	
	<xsl:text>&#10;};&#10;</xsl:text>

</xsl:template>

-->

</xsl:stylesheet>
