package com.adecosystem.news;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.adecosystem.common.ApiException;

/**
 * 仅依赖 JDK 解析 .docx：读取 word/document.xml 并提取段落文本。
 */
public final class DocxTextExtractor {

    private static final String WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String DOCUMENT_ENTRY = "word/document.xml";
    private static final int MAX_XML_BYTES = 8 * 1024 * 1024;
    private static final int MAX_CHARS = 200_000;

    private DocxTextExtractor() {
    }

    public static List<String> paragraphs(InputStream input) {
        byte[] xml = readDocumentXml(input);
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(new ByteArrayInputStream(xml));

            NodeList nodes = document.getElementsByTagNameNS(WORD_NS, "p");
            List<String> paragraphs = new ArrayList<>();
            int totalChars = 0;
            for (int i = 0; i < nodes.getLength(); i++) {
                StringBuilder text = new StringBuilder();
                collect(nodes.item(i), text);
                String paragraph = text.toString().replace('\u00a0', ' ').trim();
                if (paragraph.isEmpty()) {
                    continue;
                }
                totalChars += paragraph.length();
                if (totalChars > MAX_CHARS) {
                    throw new ApiException("Word 正文内容过长，请拆分后再导入");
                }
                paragraphs.add(paragraph);
            }
            if (paragraphs.isEmpty()) {
                throw new ApiException("没有在 Word 文档中找到可导入的正文");
            }
            return paragraphs;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException("Word 文档解析失败，请确认文件为有效的 .docx 格式");
        }
    }

    public static String content(InputStream input) {
        return String.join("\n\n", paragraphs(input));
    }

    private static byte[] readDocumentXml(InputStream input) {
        try (ZipInputStream zip = new ZipInputStream(input, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (DOCUMENT_ENTRY.equals(entry.getName())) {
                    return readLimited(zip);
                }
            }
            throw new ApiException("Word 文档中缺少正文内容");
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException("Word 文档读取失败，请确认文件为有效的 .docx 格式");
        }
    }

    private static byte[] readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > MAX_XML_BYTES) {
                throw new ApiException("Word 文档过大，无法导入");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static void collect(Node node, StringBuilder text) {
        if (node == null) {
            return;
        }
        if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
            text.append(node.getNodeValue());
            return;
        }
        if (node.getNodeType() != Node.ELEMENT_NODE) {
            return;
        }
        String localName = node.getLocalName();
        if ("t".equals(localName)) {
            text.append(node.getTextContent());
            return;
        }
        if ("tab".equals(localName) || "br".equals(localName) || "cr".equals(localName)) {
            text.append(' ');
            return;
        }
        if ("instrText".equals(localName) || "delText".equals(localName)) {
            return;
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            collect(children.item(i), text);
        }
    }
}
