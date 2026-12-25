package com.gz.xg.report;

import com.gz.xg.exception.WebException;
import com.gz.xg.util.BarcodeUtil;
import com.gz.xg.util.PdfUtil;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.ClientAnchor;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Drawing;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFAnchor;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFShape;
import org.apache.poi.xssf.usermodel.XSSFSheet;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * U8 旧库存打标条码标签 PDF 报表生成器。
 * 支持 #订单号#、#存货编号#、#存货名称#、#数量# 模板行循环填充：
 * 1. 若模板中存在名为“条码”的占位图片，则根据明细记录数将占位图锚点下移 (rowCount - 1) 行，
 *    再通过 PdfUtil.excel2Pdf/mergeExcelsToPdf 按名称替换为 Code128 条形码（保留原占位图尺寸与边距）；
 * 2. 若模板中不存在“条码”占位图片，则在最后一条明细记录下方自动插入 Code128 条形码行作为兜底。
 */
public class U8StockTagReport {

    private static final String BARCODE_SHAPE_NAME = "条码";

    private static final String[] DETAIL_PLACEHOLDERS = {
            "#订单号#", "#存货编号#", "#存货名称#", "#数量#"
    };

    private static final float BARCODE_ROW_HEIGHT_PT = 60f;

    /**
     * 填充单张 U8 旧库存标签模板并生成 PDF。
     *
     * @param templatePath 模板文件路径
     * @param data         填充数据（含 流水号、总数量、日期 及明细集合 list）
     * @return PDF 字节数组
     */
    public byte[] generate(String templatePath, Map<String, Object> data) throws Exception {
        if (!new File(templatePath).exists()) {
            throw new WebException("模板文件不存在: " + templatePath);
        }

        FillResult result = fillTemplate(templatePath, data);
        Map<String, byte[]> imageReplacements = result.hasBarcodePlaceholder
                ? buildImageReplacements(data)
                : Collections.emptyMap();
        return PdfUtil.excel2Pdf(new ByteArrayInputStream(result.excelBytes), imageReplacements);
    }

    /**
     * 批量填充并合并生成多页 U8 旧库存标签 PDF。
     *
     * @param templatePath 模板文件路径
     * @param dataList     每个标签对应的填充数据集合
     * @return 合并后的多页 PDF 字节数组
     */
    public byte[] generateBatch(String templatePath, List<Map<String, Object>> dataList) throws Exception {
        if (!new File(templatePath).exists()) {
            throw new WebException("模板文件不存在: " + templatePath);
        }
        if (dataList == null || dataList.isEmpty()) {
            return new byte[0];
        }

        List<byte[]> excelByteList = new ArrayList<>(dataList.size());
        List<Map<String, byte[]>> imageReplacementsList = new ArrayList<>(dataList.size());

        for (Map<String, Object> data : dataList) {
            FillResult result = fillTemplate(templatePath, data);
            excelByteList.add(result.excelBytes);
            imageReplacementsList.add(
                    result.hasBarcodePlaceholder
                            ? buildImageReplacements(data)
                            : Collections.emptyMap()
            );
        }

        return PdfUtil.mergeExcelsToPdf(excelByteList, imageReplacementsList);
    }

    private FillResult fillTemplate(String templatePath, Map<String, Object> data) throws Exception {
        try (FileInputStream fis = new FileInputStream(templatePath);
             Workbook workbook = WorkbookFactory.create(fis);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.getSheetAt(0);
            List<Map<String, Object>> detailList = extractDetailList(data.get("list"));
            boolean hasBarcodePlaceholder = hasBarcodePlaceholder(sheet);

            // 1. 定位包含明细占位符 #订单号# 等的模板行
            TemplateRowLocation loc = findTemplateRow(sheet);
            int barcodeRowIdx;
            int firstCol;
            int lastCol;

            if (loc != null) {
                int templateRowIdx = loc.rowIndex;
                firstCol = loc.firstCol;
                lastCol = loc.lastCol;

                Row templateRow = sheet.getRow(templateRowIdx);
                short templateRowHeight = templateRow.getHeight();
                Map<Integer, CellTemplate> cellTemplates = captureRowTemplates(templateRow);

                int rowCount = detailList.size();
                int shiftDelta = Math.max(rowCount, 1) - 1;
                if (shiftDelta > 0) {
                    int lastRowNum = sheet.getLastRowNum();
                    if (lastRowNum > templateRowIdx) {
                        sheet.shiftRows(templateRowIdx + 1, lastRowNum, shiftDelta, true, false);
                    }
                    // 显式将模板行下方的“条码”占位图片等浮动元素下移 shiftDelta 行
                    shiftPicturesBelowRow(sheet, templateRowIdx, shiftDelta);

                    for (int i = 1; i < rowCount; i++) {
                        Row targetRow = sheet.createRow(templateRowIdx + i);
                        targetRow.setHeight(templateRowHeight);
                        applyRowTemplates(targetRow, cellTemplates);
                    }
                }

                if (rowCount == 0) {
                    replaceRowPlaceholders(templateRow, Collections.emptyMap(), true);
                    barcodeRowIdx = templateRowIdx + 1;
                } else {
                    for (int i = 0; i < rowCount; i++) {
                        Row targetRow = sheet.getRow(templateRowIdx + i);
                        replaceRowPlaceholders(targetRow, detailList.get(i), false);
                    }
                    barcodeRowIdx = templateRowIdx + rowCount;
                }
            } else {
                barcodeRowIdx = sheet.getLastRowNum() + 1;
                firstCol = 0;
                lastCol = 3;
            }

            // 2. 替换工作表中可能存在的主表字段占位符（#流水号#、#总数量#、#日期#）
            replaceMasterPlaceholders(sheet, data);

            // 3. 若模板中无“条码”占位图片，则在最后一条记录下方自动插入条码行作为兜底
            if (!hasBarcodePlaceholder) {
                insertBarcodeRow(workbook, sheet, barcodeRowIdx, firstCol, lastCol, data.get("流水号"));
            }

            workbook.write(bos);
            return new FillResult(bos.toByteArray(), hasBarcodePlaceholder);
        }
    }

    private boolean hasBarcodePlaceholder(Sheet sheet) {
        if (!(sheet instanceof XSSFSheet xssfSheet)) {
            return false;
        }
        XSSFDrawing drawing = xssfSheet.getDrawingPatriarch();
        if (drawing == null) {
            return false;
        }
        for (XSSFShape shape : drawing.getShapes()) {
            if (shape instanceof XSSFPicture picture && BARCODE_SHAPE_NAME.equals(picture.getShapeName())) {
                return true;
            }
        }
        return false;
    }

    private void shiftPicturesBelowRow(Sheet sheet, int templateRowIdx, int delta) {
        if (delta <= 0 || !(sheet instanceof XSSFSheet xssfSheet)) {
            return;
        }
        XSSFDrawing drawing = xssfSheet.getDrawingPatriarch();
        if (drawing == null) {
            return;
        }
        for (XSSFShape shape : drawing.getShapes()) {
            XSSFAnchor rawAnchor = shape.getAnchor();
            if (rawAnchor instanceof XSSFClientAnchor anchor && anchor.getRow1() > templateRowIdx) {
                anchor.setRow1(anchor.getRow1() + delta);
                anchor.setRow2(anchor.getRow2() + delta);
            }
        }
    }

    private Map<String, byte[]> buildImageReplacements(Map<String, Object> data) throws Exception {
        Map<String, byte[]> imageReplacements = new HashMap<>();
        Object tagNoObj = data.get("流水号");
        if (tagNoObj != null) {
            String tagNo = String.valueOf(tagNoObj).trim();
            if (!tagNo.isEmpty()) {
                byte[] barcodeBytes = BarcodeUtil.generateCode128WithText(tagNo, 360, 70);
                if (barcodeBytes != null && barcodeBytes.length > 0) {
                    imageReplacements.put(BARCODE_SHAPE_NAME, barcodeBytes);
                }
            }
        }
        return imageReplacements;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractDetailList(Object rawList) {
        if (!(rawList instanceof List<?> list) || list.isEmpty()) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> result = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                result.add((Map<String, Object>) map);
            }
        }
        return result;
    }

    private TemplateRowLocation findTemplateRow(Sheet sheet) {
        int lastRow = sheet.getLastRowNum();
        for (int r = sheet.getFirstRowNum(); r <= lastRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            int firstCol = Integer.MAX_VALUE;
            int lastCol = -1;
            boolean matched = false;
            short minCol = row.getFirstCellNum();
            short maxCol = row.getLastCellNum();
            if (minCol < 0 || maxCol < 0) {
                continue;
            }
            for (int c = minCol; c < maxCol; c++) {
                Cell cell = row.getCell(c);
                if (cell != null && cell.getCellType() == CellType.STRING) {
                    String val = cell.getStringCellValue();
                    if (val != null && containsAnyDetailPlaceholder(val)) {
                        matched = true;
                        firstCol = Math.min(firstCol, c);
                        lastCol = Math.max(lastCol, c);
                    }
                }
            }
            if (matched) {
                return new TemplateRowLocation(r, firstCol, lastCol);
            }
        }
        return null;
    }

    private boolean containsAnyDetailPlaceholder(String value) {
        for (String placeholder : DETAIL_PLACEHOLDERS) {
            if (value.contains(placeholder)) {
                return true;
            }
        }
        return false;
    }

    private Map<Integer, CellTemplate> captureRowTemplates(Row row) {
        Map<Integer, CellTemplate> map = new HashMap<>();
        short minCol = row.getFirstCellNum();
        short maxCol = row.getLastCellNum();
        if (minCol < 0 || maxCol < 0) {
            return map;
        }
        for (int c = minCol; c < maxCol; c++) {
            Cell cell = row.getCell(c);
            if (cell != null) {
                String text = cell.getCellType() == CellType.STRING ? cell.getStringCellValue() : null;
                map.put(c, new CellTemplate(cell.getCellStyle(), text));
            }
        }
        return map;
    }

    private void applyRowTemplates(Row targetRow, Map<Integer, CellTemplate> templates) {
        for (Map.Entry<Integer, CellTemplate> entry : templates.entrySet()) {
            Cell cell = targetRow.createCell(entry.getKey());
            CellTemplate tpl = entry.getValue();
            if (tpl.style != null) {
                cell.setCellStyle(tpl.style);
            }
            if (tpl.text != null) {
                cell.setCellValue(tpl.text);
            }
        }
    }

    private void replaceRowPlaceholders(Row row, Map<String, Object> item, boolean clearIfMissing) {
        if (row == null) {
            return;
        }
        short minCol = row.getFirstCellNum();
        short maxCol = row.getLastCellNum();
        if (minCol < 0 || maxCol < 0) {
            return;
        }
        for (int c = minCol; c < maxCol; c++) {
            Cell cell = row.getCell(c);
            if (cell == null || cell.getCellType() != CellType.STRING) {
                continue;
            }
            String text = cell.getStringCellValue();
            if (text == null || !text.contains("#")) {
                continue;
            }
            String replaced = text;
            for (Map.Entry<String, Object> entry : item.entrySet()) {
                String token = "#" + entry.getKey() + "#";
                if (replaced.contains(token)) {
                    String val = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
                    replaced = replaced.replace(token, val);
                }
            }
            if (clearIfMissing) {
                for (String placeholder : DETAIL_PLACEHOLDERS) {
                    replaced = replaced.replace(placeholder, "");
                }
            }
            cell.setCellValue(replaced);
        }
    }

    private void replaceMasterPlaceholders(Sheet sheet, Map<String, Object> data) {
        int lastRow = sheet.getLastRowNum();
        for (int r = sheet.getFirstRowNum(); r <= lastRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            short minCol = row.getFirstCellNum();
            short maxCol = row.getLastCellNum();
            if (minCol < 0 || maxCol < 0) {
                continue;
            }
            for (int c = minCol; c < maxCol; c++) {
                Cell cell = row.getCell(c);
                if (cell == null || cell.getCellType() != CellType.STRING) {
                    continue;
                }
                String text = cell.getStringCellValue();
                if (text == null || !text.contains("#")) {
                    continue;
                }
                String replaced = text;
                for (Map.Entry<String, Object> entry : data.entrySet()) {
                    if ("list".equals(entry.getKey())) {
                        continue;
                    }
                    String token = "#" + entry.getKey() + "#";
                    if (replaced.contains(token)) {
                        String val = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
                        replaced = replaced.replace(token, val);
                    }
                }
                if (!replaced.equals(text)) {
                    cell.setCellValue(replaced);
                }
            }
        }
    }

    private void insertBarcodeRow(
            Workbook workbook,
            Sheet sheet,
            int barcodeRowIdx,
            int firstCol,
            int lastCol,
            Object tagNoObj
    ) throws Exception {
        if (tagNoObj == null) {
            return;
        }
        String tagNo = String.valueOf(tagNoObj).trim();
        if (tagNo.isEmpty()) {
            return;
        }

        byte[] barcodeBytes = BarcodeUtil.generateCode128WithText(tagNo, 360, 70);
        if (barcodeBytes == null || barcodeBytes.length == 0) {
            return;
        }

        int lastRowNum = sheet.getLastRowNum();
        if (barcodeRowIdx <= lastRowNum) {
            sheet.shiftRows(barcodeRowIdx, lastRowNum, 1, true, false);
        }

        Row barcodeRow = sheet.createRow(barcodeRowIdx);
        barcodeRow.setHeightInPoints(BARCODE_ROW_HEIGHT_PT);
        for (int c = firstCol; c <= lastCol; c++) {
            barcodeRow.createCell(c);
        }
        if (lastCol > firstCol) {
            sheet.addMergedRegion(new CellRangeAddress(barcodeRowIdx, barcodeRowIdx, firstCol, lastCol));
        }

        int pictureIdx = workbook.addPicture(barcodeBytes, Workbook.PICTURE_TYPE_PNG);
        CreationHelper helper = workbook.getCreationHelper();
        Drawing<?> drawing = sheet.createDrawingPatriarch();
        ClientAnchor anchor = helper.createClientAnchor();
        anchor.setCol1(firstCol);
        anchor.setRow1(barcodeRowIdx);
        anchor.setCol2(lastCol + 1);
        anchor.setRow2(barcodeRowIdx + 1);
        anchor.setAnchorType(ClientAnchor.AnchorType.MOVE_AND_RESIZE);
        drawing.createPicture(anchor, pictureIdx);
    }

    private record FillResult(byte[] excelBytes, boolean hasBarcodePlaceholder) {
    }

    private record TemplateRowLocation(int rowIndex, int firstCol, int lastCol) {
    }

    private record CellTemplate(CellStyle style, String text) {
    }
}
