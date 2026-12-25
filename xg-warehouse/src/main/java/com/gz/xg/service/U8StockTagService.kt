package com.gz.xg.service

import com.gz.xg.UserContext
import com.gz.xg.base.BaseService
import com.gz.xg.config.resource.StaticYmlConfig
import com.gz.xg.domain.dto.U8StockTagDetailDto
import com.gz.xg.domain.dto.U8StockTagDto
import com.gz.xg.domain.entity.U8StockTag
import com.gz.xg.domain.entity.U8StockTagDetail
import com.gz.xg.domain.req.AddU8StockTagReq
import com.gz.xg.exception.WebException
import com.gz.xg.report.U8StockTagReport
import com.gz.xg.service.plus.FileTempPlusService
import com.gz.xg.service.plus.U8StockPlusService
import com.gz.xg.service.plus.U8StockTagDetailPlusService
import com.gz.xg.service.plus.U8StockTagPlusService
import com.gz.xg.util.IdUtil
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * U8 旧库存打标业务服务。
 */
@Service
class U8StockTagService(
    private val plusService: U8StockTagPlusService,
    private val detailPlusService: U8StockTagDetailPlusService,
    private val u8StockPlusService: U8StockPlusService,
    private val sysSequenceService: SysSequenceService,
    private val fileTempPlusService: FileTempPlusService,
    private val staticYmlConfig: StaticYmlConfig,
    private val transactionManager: PlatformTransactionManager
) : BaseService() {

    companion object {
        const val U8_STOCK_TAG_TEMP_TYPE = 2
    }

    /**
     * 新增 U8 打标单并生成条码标签 PDF（仅记录主/明细数据，不扣减 U8Stock，也不入库到 StockInventory）。
     * 校验同一 U8Stock 累计打标数量不大于其库存数量。
     */
    fun add(req: AddU8StockTagReq): ByteArray? {
        if (req.items.isEmpty()) {
            throw WebException("打标明细不能为空")
        }

        val mergedQtyByStockId = linkedMapOf<String, BigDecimal>()
        for ((index, item) in req.items.withIndex()) {
            val stockId = item.u8StockId.trim()
            if (stockId.isBlank()) {
                throw WebException("第${index + 1}行u8StockId不能为空")
            }
            if (item.qty <= BigDecimal.ZERO) {
                throw WebException("第${index + 1}行数量必须大于0")
            }
            mergedQtyByStockId[stockId] = (mergedQtyByStockId[stockId] ?: BigDecimal.ZERO).add(item.qty)
        }

        val stockIds = mergedQtyByStockId.keys.toList()
        val u8StockMap = u8StockPlusService.listByIds(stockIds)
            .filter { it.deleted == null || it.deleted == false }
            .associateBy { it.id }

        for (stockId in stockIds) {
            if (!u8StockMap.containsKey(stockId)) {
                throw WebException("旧库存记录【$stockId】不存在或已删除")
            }
        }

        val usedQtyMap = detailPlusService.sumActiveQtyByU8StockIds(stockIds)
        var totalQty = BigDecimal.ZERO
        for ((stockId, addQty) in mergedQtyByStockId) {
            val u8Stock = u8StockMap.getValue(stockId)
            val stockQty = u8Stock.qty ?: BigDecimal.ZERO
            val usedQty = usedQtyMap[stockId] ?: BigDecimal.ZERO
            val totalAfter = usedQty.add(addQty)
            if (totalAfter > stockQty) {
                throw WebException(
                    "旧库存【${u8Stock.inventoryCode} / ${u8Stock.locCode}】打标累计数量(${totalAfter})不能大于库存数量(${stockQty})"
                )
            }
            totalQty = totalQty.add(addQty)
        }

        val tagId = IdUtil.generateId()
        val tagNo = sysSequenceService.generateU8StockTag()
        val user = UserContext.get()
        val now = LocalDateTime.now()

        val master = U8StockTag().apply {
            id = tagId
            this.tagNo = tagNo
            qty = totalQty
            userId = user?.userId
            realName = user?.realName ?: user?.username
            createTime = now
            deleted = false
        }

        val details = mergedQtyByStockId.map { (stockId, qty) ->
            val u8Stock = u8StockMap.getValue(stockId)
            U8StockTagDetail().apply {
                id = IdUtil.generateId()
                this.tagId = tagId
                u8StockId = stockId
                erpOrderNo = u8Stock.erpOrderNo
                inventoryCode = u8Stock.inventoryCode
                inventoryName = u8Stock.inventoryName
                this.qty = qty
                deleted = false
            }
        }

        TransactionTemplate(transactionManager).executeWithoutResult {
            plusService.save(master)
            detailPlusService.saveBatch(details)
        }

        val fileTemp = fileTempPlusService.findByIdOrDefault(req.tempId, U8_STOCK_TAG_TEMP_TYPE)
        if (fileTemp == null || fileTemp.path.isNullOrBlank()) {
            log.info("未配置 U8 旧库存打标模板(type={})，跳过 PDF 生成: tagNo={}", U8_STOCK_TAG_TEMP_TYPE, tagNo)
            return null
        }

        val templatePath = "${staticYmlConfig.fullTemplate()}${File.separator}${fileTemp.path}"
        return U8StockTagReport().generate(templatePath, prepareReportData(master, details))
    }

    /**
     * 查询 U8 旧库存打标单列表（含明细）。
     */
    fun list(
        tagNo: String? = null,
        erpOrderNo: String? = null,
        startDate: String? = null,
        endDate: String? = null
    ): List<U8StockTagDto> {
        val cleanErpOrderNo = erpOrderNo?.trim()?.takeIf { it.isNotBlank() }
        val filterTagIds = if (cleanErpOrderNo != null) {
            val matchedIds = detailPlusService.listActiveTagIdsByErpOrderNo(cleanErpOrderNo)
            if (matchedIds.isEmpty()) return emptyList()
            matchedIds
        } else {
            null
        }

        val startTime = parseDate(startDate, isEnd = false)
        val endTime = parseDate(endDate, isEnd = true)

        val masters = plusService.listActive(
            tagNo = tagNo,
            tagIds = filterTagIds,
            startTime = startTime,
            endTime = endTime
        )
        if (masters.isEmpty()) return emptyList()

        val tagIds = masters.mapNotNull { it.id }
        val detailsByTagId = detailPlusService.listActiveByTagIds(tagIds)
            .groupBy { it.tagId }

        return masters.map { master ->
            val details = (detailsByTagId[master.id] ?: emptyList()).map { d ->
                U8StockTagDetailDto(
                    id = d.id,
                    tagId = d.tagId,
                    u8StockId = d.u8StockId,
                    erpOrderNo = d.erpOrderNo,
                    inventoryCode = d.inventoryCode,
                    inventoryName = d.inventoryName,
                    qty = d.qty
                )
            }
            U8StockTagDto(
                id = master.id,
                tagNo = master.tagNo,
                qty = master.qty,
                userId = master.userId,
                realName = master.realName,
                createTime = master.createTime,
                details = details
            )
        }
    }

    private fun parseDate(raw: String?, isEnd: Boolean): LocalDateTime? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val date = LocalDate.parse(clean.take(10))
            if (isEnd) date.atTime(LocalTime.MAX) else date.atStartOfDay()
        }.getOrNull()
    }

    /**
     * 按打标单主键补打 U8 旧库存条码标签 PDF。
     */
    fun reprint(id: String, tempId: String? = null): ByteArray {
        val cleanId = id.trim()
        if (cleanId.isBlank()) {
            throw WebException("打标单ID不能为空")
        }
        val master = plusService.getById(cleanId)
            ?.takeIf { it.deleted == null || it.deleted == false }
            ?: throw WebException("U8打标单【$cleanId】不存在或已删除")

        val details = detailPlusService.listActiveByTagIds(listOf(cleanId))
        if (details.isEmpty()) {
            throw WebException("U8打标单【${master.tagNo}】没有有效明细")
        }

        val fileTemp = fileTempPlusService.findByIdOrDefault(tempId, U8_STOCK_TAG_TEMP_TYPE)
        if (fileTemp == null || fileTemp.path.isNullOrBlank()) {
            throw WebException("打印模板文件未上传")
        }

        val templatePath = "${staticYmlConfig.fullTemplate()}${File.separator}${fileTemp.path}"
        return U8StockTagReport().generate(templatePath, prepareReportData(master, details))
    }

    private fun prepareReportData(master: U8StockTag, details: List<U8StockTagDetail>): Map<String, Any> {
        val list = details.map { detail ->
            linkedMapOf<String, Any>(
                "订单号" to (detail.erpOrderNo ?: ""),
                "存货编号" to (detail.inventoryCode ?: ""),
                "存货名称" to (detail.inventoryName ?: ""),
                "数量" to (detail.qty?.stripTrailingZeros()?.toPlainString() ?: "0")
            )
        }
        return hashMapOf(
            "流水号" to (master.tagNo ?: ""),
            "总数量" to (master.qty?.stripTrailingZeros()?.toPlainString() ?: "0"),
            "日期" to (master.createTime ?: LocalDateTime.now()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd")),
            "list" to list
        )
    }
}
