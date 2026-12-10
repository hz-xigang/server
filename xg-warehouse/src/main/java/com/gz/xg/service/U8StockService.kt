package com.gz.xg.service

import cn.afterturn.easypoi.excel.ExcelImportUtil
import cn.afterturn.easypoi.excel.entity.ImportParams
import com.gz.xg.base.BaseService
import com.gz.xg.domain.dto.U8StockDto
import com.gz.xg.domain.dto.U8StockExcelDto
import com.gz.xg.domain.entity.U8Stock
import com.gz.xg.domain.mapstruct.U8StockMapStruct
import com.gz.xg.exception.WebException
import com.gz.xg.service.plus.LocArchivePlusService
import com.gz.xg.service.plus.U8StockPlusService
import com.gz.xg.util.IdUtil
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.multipart.MultipartFile
import java.math.BigDecimal

/**
 * 用友旧库存业务服务（与实时动态库存 StockInventory 独立）。
 */
@Service
class U8StockService(
    private val plusService: U8StockPlusService,
    private val mapStruct: U8StockMapStruct,
    private val locArchivePlusService: LocArchivePlusService,
    private val transactionManager: PlatformTransactionManager
) : BaseService() {

    private data class StockKey(
        val erpOrderNo: String,
        val inventoryCode: String,
        val locCode: String
    )

    private data class MergedRow(
        val erpOrderNo: String?,
        val inventoryCode: String,
        val inventoryName: String,
        val locCode: String,
        val locId: String,
        var qty: BigDecimal
    )

    /**
     * Excel 批量导入用友旧库存，重复数据（按 ERP单号 + 存货编码 + 库位编码）累加数量。
     */
    fun importExcel(file: MultipartFile): Map<String, Any> {
        if (file.isEmpty) {
            throw WebException("上传的Excel文件不能为空")
        }
        val fileName = file.originalFilename?.lowercase().orEmpty()
        if (!fileName.endsWith(".xls") && !fileName.endsWith(".xlsx")) {
            throw WebException("仅支持 .xls 或 .xlsx 格式的Excel文件")
        }

        val rows: List<U8StockExcelDto> = try {
            val params = ImportParams().apply {
                titleRows = 0
                headRows = 1
            }
            file.inputStream.use { input ->
                ExcelImportUtil.importExcel(input, U8StockExcelDto::class.java, params) ?: emptyList()
            }
        } catch (e: WebException) {
            throw e
        } catch (e: Exception) {
            log.error("解析用友旧库存Excel失败", e)
            throw WebException("Excel解析失败，请检查文件格式和表头是否正确")
        }

        val validRows = rows.withIndex().filter { (_, row) ->
            !row.erpOrderNo.isNullOrBlank() ||
                !row.inventoryCode.isNullOrBlank() ||
                !row.inventoryName.isNullOrBlank() ||
                !row.locCode.isNullOrBlank() ||
                row.qty != null
        }
        if (validRows.isEmpty()) {
            throw WebException("Excel文件中没有有效数据")
        }

        val locCodes = validRows.mapNotNull { it.value.locCode?.trim()?.takeIf(String::isNotBlank) }.distinct()
        val locIdMap = if (locCodes.isEmpty()) {
            emptyMap()
        } else {
            locArchivePlusService.listByCode(locCodes)
                .filter { it.deleted == null || it.deleted == 0 }
                .associateBy({ it.locCode.trim() }, { it.id?.trim().orEmpty() })
        }

        val mergedMap = linkedMapOf<StockKey, MergedRow>()
        for ((index, row) in validRows) {
            val excelRowNum = index + 2
            val inventoryCode = row.inventoryCode?.trim().orEmpty()
            val inventoryName = row.inventoryName?.trim().orEmpty()
            val locCode = row.locCode?.trim().orEmpty()
            val qty = row.qty

            if (inventoryCode.isBlank()) {
                throw WebException("第${excelRowNum}行存货编码不能为空")
            }
            if (inventoryName.isBlank()) {
                throw WebException("第${excelRowNum}行存货名称不能为空")
            }
            if (locCode.isBlank()) {
                throw WebException("第${excelRowNum}行库位编码不能为空")
            }
            if (qty == null || qty <= BigDecimal.ZERO) {
                throw WebException("第${excelRowNum}行数量必须大于0")
            }
            val locId = locIdMap[locCode]
                ?.takeIf { it.isNotBlank() }
                ?: throw WebException("第${excelRowNum}行库位编码【$locCode】不存在")

            val normalizedErpOrderNo = row.erpOrderNo?.trim()?.takeIf { it.isNotBlank() }
            val key = StockKey(
                erpOrderNo = normalizedErpOrderNo.orEmpty(),
                inventoryCode = inventoryCode,
                locCode = locCode
            )
            val existingMerged = mergedMap[key]
            if (existingMerged != null) {
                existingMerged.qty = existingMerged.qty.add(qty)
            } else {
                mergedMap[key] = MergedRow(
                    erpOrderNo = normalizedErpOrderNo,
                    inventoryCode = inventoryCode,
                    inventoryName = inventoryName,
                    locCode = locCode,
                    locId = locId,
                    qty = qty
                )
            }
        }

        val inventoryCodes = mergedMap.values.map { it.inventoryCode }.distinct()
        val existingList = plusService.listActiveByCodes(inventoryCodes, locCodes)
        val existingMap = existingList.associateBy {
            StockKey(
                erpOrderNo = it.erpOrderNo?.trim().orEmpty(),
                inventoryCode = it.inventoryCode.trim(),
                locCode = it.locCode.trim()
            )
        }

        val toInsert = mutableListOf<U8Stock>()
        val toUpdate = mutableListOf<U8Stock>()

        for ((key, merged) in mergedMap) {
            val existing = existingMap[key]
            if (existing != null) {
                existing.qty = (existing.qty ?: BigDecimal.ZERO).add(merged.qty)
                existing.inventoryName = merged.inventoryName
                existing.locId = merged.locId
                existing.deleted = false
                toUpdate.add(existing)
            } else {
                toInsert.add(U8Stock().apply {
                    id = IdUtil.generateId()
                    erpOrderNo = merged.erpOrderNo
                    inventoryCode = merged.inventoryCode
                    inventoryName = merged.inventoryName
                    locCode = merged.locCode
                    locId = merged.locId
                    qty = merged.qty
                    deleted = false
                })
            }
        }

        TransactionTemplate(transactionManager).executeWithoutResult {
            if (toUpdate.isNotEmpty()) {
                plusService.updateBatchById(toUpdate)
            }
            if (toInsert.isNotEmpty()) {
                plusService.saveBatch(toInsert)
            }
        }

        return mapOf(
            "totalRows" to validRows.size,
            "mergedRows" to mergedMap.size,
            "insertedCount" to toInsert.size,
            "updatedCount" to toUpdate.size
        )
    }

    /**
     * 按 ERP 单号和库位 ID（均可为空）查询用友旧库存列表。
     */
    fun list(erpOrderNo: String? = null, locId: String? = null): List<U8StockDto> {
        val entities = plusService.listByErpOrderNoAndLocId(erpOrderNo, locId)
        return mapStruct.toDtoList(entities)
    }

    /**
     * 分页查询用友旧库存（占位空方法）。
     * 
     */
    fun page(): Map<String, Any> {
        return emptyPage()
    }
}
