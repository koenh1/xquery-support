<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
  version="2.0" xmlns:g="http://www.w3.org/2001/03/XPath/grammar"
  xmlns:xs="http://www.w3.org/2001/XMLSchema"
  xmlns:xdmp="http://marklogic.com/xdmp"
  xmlns:fn="http://www.w3.org/2005/xpath-functions">
  
  <xsl:output method="text"/>
  
  <xsl:key name="ref" match="*[@ref]" use="@ref"/>

  <xsl:key name="module" match="FunctionCall[@module]" use="@module"/>
  <xsl:key name="moduleid" match="FunctionCall[@module]" use="concat(ancestor::Module/@id,';',@module)"/>

  <xsl:template match="/">
	<xsl:text>digraph DFA {&#10;</xsl:text>
	<xsl:apply-templates/>
 	<xsl:text>&#10;}&#10;</xsl:text>
  </xsl:template>

  
  <xsl:template match="Folder">
  	<xsl:choose>
	  	<xsl:when test="count(*) gt 1">
	  	<xsl:text>subgraph g</xsl:text><xsl:value-of select="generate-id()"/><xsl:text>{&#10;</xsl:text>
	  		<xsl:text>label="</xsl:text><xsl:value-of select="@name"/><xsl:text>";&#10;</xsl:text>
	  		<xsl:text>cluster=true;&#10;</xsl:text>
			<xsl:apply-templates/>
			<xsl:text>&#10;}&#10;</xsl:text>
	  	</xsl:when>
	  	<xsl:otherwise>
			<xsl:apply-templates/>
	  	</xsl:otherwise>
  	</xsl:choose>
  </xsl:template>
  
  <xsl:template match="Module">
	<xsl:variable name="id" select="@id"/>
	<xsl:variable name="refs">
		<xsl:for-each select="key('module',$id)">
		<xsl:variable name="a" select="ancestor::Module"/>
		<xsl:if test="$a/@id!=$id">
			<xsl:if test="generate-id(.)=generate-id(key('moduleid',concat($a/@id,';',$id))[1])">
			<xsl:text>node</xsl:text><xsl:value-of select="$a/@id"/>-&gt;node<xsl:value-of select="$id"/><xsl:text>;&#10;</xsl:text>
			</xsl:if>
		</xsl:if>
		</xsl:for-each>
	</xsl:variable>
	<xsl:if test="$refs!='' or .//FunctionCall[@module][@module!=$id]">
		<xsl:text>node</xsl:text><xsl:value-of select="@id"/>[label="<xsl:value-of select="@path"/>",tooltip="<xsl:value-of select="ancestor::Folder[1]/@name"/><xsl:text>"];&#10;</xsl:text>
		<xsl:value-of select="$refs"/>
	</xsl:if>
  </xsl:template>
  
</xsl:stylesheet>