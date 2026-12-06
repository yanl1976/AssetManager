package com.tedri.assetmanager.common;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 零依赖轻量 XLSX 生成器：标题/副标题/表头/斑马纹/边框/金额格式/列宽/冻结/筛选/合计。 */
public final class SimpleXlsx {
    private SimpleXlsx() {}

    public record Column(String header, int width) {}

    public static void write(OutputStream out, String title, String subtitle,
                             List<Column> columns, List<List<Object>> rows,
                             int amountColumnIndex, String totalLabel) throws IOException {
        int colCount = columns.size();
        StringBuilder sheet = new StringBuilder();
        sheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                .append("<sheetViews><sheetView workbookViewId=\"0\">")
                .append("<pane ySplit=\"3\" topLeftCell=\"A4\" activePane=\"bottomLeft\" state=\"frozen\"/>")
                .append("</sheetView></sheetViews><sheetFormatPr defaultRowHeight=\"16\"/><cols>");
        for (int i = 0; i < colCount; i++) {
            sheet.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1)
                    .append("\" width=\"").append(columns.get(i).width()).append("\" customWidth=\"1\"/>");
        }
        sheet.append("</cols><sheetData>");

        sheet.append("<row r=\"1\" ht=\"30\" customHeight=\"1\"><c r=\"A1\" s=\"1\" t=\"inlineStr\"><is><t>")
                .append(esc(title)).append("</t></is></c></row>");
        sheet.append("<row r=\"2\" ht=\"22\" customHeight=\"1\"><c r=\"A2\" s=\"2\" t=\"inlineStr\"><is><t>")
                .append(esc(subtitle)).append("</t></is></c></row>");

        sheet.append("<row r=\"3\" ht=\"26\" customHeight=\"1\">");
        for (int i = 0; i < colCount; i++) {
            sheet.append("<c r=\"").append(colName(i)).append("3\" s=\"3\" t=\"inlineStr\"><is><t>")
                    .append(esc(columns.get(i).header())).append("</t></is></c>");
        }
        sheet.append("</row>");

        int rowNum = 4;
        BigDecimal total = BigDecimal.ZERO;
        for (List<Object> row : rows) {
            sheet.append("<row r=\"").append(rowNum).append("\">");
            for (int i = 0; i < colCount; i++) {
                Object value = i < row.size() ? row.get(i) : null;
                int style = 4 + (rowNum % 2 == 0 ? 1 : 0);
                String ref = colName(i) + rowNum;
                if (value instanceof BigDecimal amount) {
                    style = 6 + (rowNum % 2 == 0 ? 1 : 0);
                    if (i == amountColumnIndex) total = total.add(amount);
                    sheet.append("<c r=\"").append(ref).append("\" s=\"").append(style)
                            .append("\"><v>").append(amount.toPlainString()).append("</v></c>");
                } else if (value instanceof Number number) {
                    sheet.append("<c r=\"").append(ref).append("\" s=\"").append(style)
                            .append("\"><v>").append(number).append("</v></c>");
                } else {
                    sheet.append("<c r=\"").append(ref).append("\" s=\"").append(style)
                            .append("\" t=\"inlineStr\"><is><t>").append(esc(value == null ? "" : String.valueOf(value)))
                            .append("</t></is></c>");
                }
            }
            sheet.append("</row>");
            rowNum++;
        }
        int lastDataRow = rowNum - 1;
        if (totalLabel != null && amountColumnIndex >= 0) {
            sheet.append("<row r=\"").append(rowNum).append("\" ht=\"24\" customHeight=\"1\">");
            for (int i = 0; i < colCount; i++) {
                String ref = colName(i) + rowNum;
                if (i == amountColumnIndex - 1 && totalLabel != null) {
                    sheet.append("<c r=\"").append(ref).append("\" s=\"8\" t=\"inlineStr\"><is><t>")
                            .append(esc(totalLabel)).append("</t></is></c>");
                } else if (i == amountColumnIndex) {
                    sheet.append("<c r=\"").append(ref).append("\" s=\"9\"><v>")
                            .append(total.toPlainString()).append("</v></c>");
                } else {
                    sheet.append("<c r=\"").append(ref).append("\" s=\"8\"/>");
                }
            }
            sheet.append("</row>");
            rowNum++;
        }
        sheet.append("</sheetData>")
                .append("<autoFilter ref=\"A3:").append(colName(colCount - 1)).append(lastDataRow).append("\"/>")
                .append("<mergeCells count=\"2\"><mergeCell ref=\"A1:").append(colName(colCount - 1))
                .append("1\"/><mergeCell ref=\"A2:").append(colName(colCount - 1)).append("2\"/></mergeCells>")
                .append("</worksheet>");

        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "[Content_Types].xml", contentTypes());
            put(zip, "_rels/.rels", rels());
            put(zip, "xl/workbook.xml", workbook());
            put(zip, "xl/_rels/workbook.xml.rels", workbookRels());
            put(zip, "xl/styles.xml", styles());
            put(zip, "xl/worksheets/sheet1.xml", sheet.toString());
        }
    }

    private static void put(ZipOutputStream zip, String path, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String contentTypes() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                + "</Types>";
    }

    private static String rels() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
    }

    private static String workbook() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"资产台账\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
    }

    private static String workbookRels() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>";
    }

    private static String styles() {
        String thin = "<left style=\"thin\"><color rgb=\"FFD6DEEA\"/></left>"
                + "<right style=\"thin\"><color rgb=\"FFD6DEEA\"/></right>"
                + "<top style=\"thin\"><color rgb=\"FFD6DEEA\"/></top>"
                + "<bottom style=\"thin\"><color rgb=\"FFD6DEEA\"/></bottom><diagonal/>";
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"#,##0.00\"/></numFmts>"
                + "<fonts count=\"4\">"
                + "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"15\"/><color rgb=\"FF1F4E79\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "</fonts>"
                + "<fills count=\"5\">"
                + "<fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF1F4E79\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFF5F8FC\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFFFF2CC\"/><bgColor indexed=\"64\"/></patternFill></fill>"
                + "</fills>"
                + "<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border>"
                + "<border>" + thin + "</border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"10\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyAlignment=\"1\"><alignment vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyAlignment=\"1\"><alignment vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"4\" borderId=\"1\" xfId=\"0\"/>"
                + "<xf numFmtId=\"164\" fontId=\"3\" fillId=\"4\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\"/></xf>"
                + "</cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>";
    }

    private static String colName(int index) {
        StringBuilder sb = new StringBuilder();
        int n = index + 1;
        while (n > 0) {
            n--;
            sb.insert(0, (char) ('A' + n % 26));
            n /= 26;
        }
        return sb.toString();
    }

    private static String esc(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }
}
