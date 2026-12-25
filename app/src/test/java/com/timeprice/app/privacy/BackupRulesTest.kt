package com.timeprice.app.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BackupRulesTest {
    @Test
    fun manifestDisablesBackupAndReferencesBothRuleResources() {
        val application = applicationElement()

        assertEquals("false", application.androidAttribute("allowBackup"))
        assertEquals("@xml/data_extraction_rules", application.androidAttribute("dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.androidAttribute("fullBackupContent"))
    }

    @Test
    fun dataExtractionRulesExcludeEveryDomainFromCloudBackupAndDeviceTransfer() {
        val rules = referencedXmlRoot("dataExtractionRules")

        assertEquals("data-extraction-rules", rules.tagName)
        val sections = rules.childElements()
        assertEquals(listOf("cloud-backup", "device-transfer"), sections.map { it.tagName })
        sections.forEach { section ->
            assertExcludesEveryWholeDomain(section)
        }
    }

    @Test
    fun fullBackupContentExcludesEveryDomainForLegacyAutoBackup() {
        val rules = referencedXmlRoot("fullBackupContent")

        assertEquals("full-backup-content", rules.tagName)
        assertExcludesEveryWholeDomain(rules)
    }

    private fun assertExcludesEveryWholeDomain(parent: Element) {
        val exclusions = parent.childElements()
        assertTrue(
            "${parent.tagName} may contain only <exclude> rules",
            exclusions.all { it.tagName == "exclude" }
        )
        assertEquals("One exclusion per supported domain", expectedDomains, exclusions.map { it.getAttribute("domain") }.toSet())
        assertEquals("No duplicate domain exclusions", expectedDomains.size, exclusions.size)

        exclusions.forEach { exclusion ->
            assertEquals("Only domain and path attributes belong on <exclude>", setOf("domain", "path"), exclusion.attributeNames())
            assertEquals("${exclusion.getAttribute("domain")} must exclude its entire tree", ".", exclusion.getAttribute("path"))
        }
    }

    private fun referencedXmlRoot(manifestAttribute: String): Element {
        val reference = applicationElement().androidAttribute(manifestAttribute)
        val prefix = "@xml/"
        assertTrue("$manifestAttribute must reference an xml resource", reference.startsWith(prefix))
        val resource = File("src/main/res/xml/${reference.removePrefix(prefix)}.xml")
        assertTrue("${resource.path} must exist", resource.isFile)
        return parseXml(resource).documentElement
    }

    private fun applicationElement(): Element = parseXml(File("src/main/AndroidManifest.xml"))
        .documentElement
        .childElements()
        .single { it.tagName == "application" }

    private fun parseXml(file: File) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(file)

    private fun Element.androidAttribute(name: String): String =
        getAttributeNS(ANDROID_NAMESPACE, name)

    private fun Element.childElements(): List<Element> {
        val elements = mutableListOf<Element>()
        var child = firstChild
        while (child != null) {
            if (child is Element) elements += child
            child = child.nextSibling
        }
        return elements
    }

    private fun Element.attributeNames(): Set<String> {
        val names = mutableSetOf<String>()
        for (index in 0 until attributes.length) {
            names += attributes.item(index).nodeName
        }
        return names
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
        val expectedDomains = setOf(
            "root",
            "file",
            "database",
            "sharedpref",
            "device_root",
            "device_file",
            "device_database",
            "device_sharedpref",
            "external"
        )
    }
}
