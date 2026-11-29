package com.qingyi5427.ngaqing.data.repository

import android.util.Xml
import java.io.StringReader
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParser.CDSECT
import org.xmlpull.v1.XmlPullParser.DOCDECL
import org.xmlpull.v1.XmlPullParser.END_DOCUMENT
import org.xmlpull.v1.XmlPullParser.END_TAG
import org.xmlpull.v1.XmlPullParser.ENTITY_REF
import org.xmlpull.v1.XmlPullParser.START_TAG
import org.xmlpull.v1.XmlPullParser.TEXT

private val readerFields = setOf("__R", "__T", "__U", "__ROWS", "__R__ROWS_PAGE", "__GLOBAL")
private val searchFields = setOf("__T", "__U", "__F", "__ROWS", "__T__ROWS_PAGE")

/** Project NGA's compact reader XML onto the field shape used by the existing post mapper. */
internal fun parseReaderXml(source: String): JSONObject = parseNgaXml(source, readerFields)

internal fun parseTopicSearchXml(source: String): JSONObject = parseNgaXml(source, searchFields)

private fun parseNgaXml(source: String, acceptedFields: Set<String>): JSONObject {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    parser.setInput(StringReader(source))
    while (parser.eventType != START_TAG) {
        check(parser.eventType != DOCDECL && parser.eventType != END_DOCUMENT)
        parser.nextToken()
    }
    check(parser.name == "root")
    val data = JSONObject()
    while (parser.nextToken() != END_TAG) {
        check(parser.eventType != DOCDECL && parser.eventType != END_DOCUMENT)
        if (parser.eventType == START_TAG) {
            val field = parser.name
            if (field in acceptedFields) data.put(field, readReaderElement(parser))
            else skipReaderElement(parser)
        }
    }
    while (parser.nextToken() != END_DOCUMENT) {
        check(parser.eventType != START_TAG && parser.eventType != DOCDECL)
    }
    return JSONObject().put("data", data)
}

private fun readReaderElement(parser: XmlPullParser): Any {
    check(parser.depth <= 16)
    val containerName = parser.name
    val children = JSONObject()
    val text = StringBuilder()
    var itemIndex = 0
    while (true) {
        when (parser.nextToken()) {
            START_TAG -> {
                val name = parser.name
                val value = readReaderElement(parser)
                val key = when {
                    name != "item" -> name
                    containerName == "__U" && value is JSONObject ->
                        value.optString("uid").ifBlank { (itemIndex++).toString() }
                    else -> (itemIndex++).toString()
                }
                children.put(key, value)
            }
            TEXT, CDSECT, ENTITY_REF -> text.append(parser.text.orEmpty())
            END_TAG -> return if (children.length() > 0) children else text.toString()
            END_DOCUMENT, DOCDECL -> error("Incomplete reader XML")
        }
    }
}

private fun skipReaderElement(parser: XmlPullParser) {
    val depth = parser.depth
    do {
        val token = parser.nextToken()
        check(token != END_DOCUMENT && token != DOCDECL)
    } while (token != END_TAG || parser.depth != depth)
}
