package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 扫描盘点记录主表
 */
@Data
@TableName("stockCheck")
public class StockCheck {

    /**
     * 全局唯一主键ID
     */
    @TableId
    private String id;

    /**
     * 盘点单号/流水批次号
     */
    private String receiptNo;

    /**
     * 仓库编码(如: 01)
     */
    private String warehouseCode;

    /**
     * 盘点库位编码(如: A-01-02)
     */
    private String locCode;

    /**
     * 库位ID
     */
    private String locId;

    /**
     * 本次实盘条码总数(箱数)
     */
    private Integer tagCount;

    /**
     * 本次实盘物料总数量
     */
    private BigDecimal qty;

    /**
     * 盘点人ID
     */
    private String userId;

    /**
     * 盘点人姓名
     */
    private String username;

    /**
     * 盘点提交时间
     */
    private LocalDateTime createTime;

    /**
     * 逻辑删除(0:正常, 1:已删除)
     */
    private Integer deleted;

    /**
     * 备注
     */
    private String remark;

}
