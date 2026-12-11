package com.gz.xg.domain.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * U8 旧库存出库主表
 */
@Data
@TableName("U8StockOut")
public class U8StockOut {

    /**
     * 主键 ID
     */
    @TableId
    private String id;

    /**
     * 出库单号
     */
    private String receiptNo;

    /**
     * 发货单号
     */
    private String shipOrderNo;

    /**
     * 本次出库总数量
     */
    private BigDecimal qty;

    /**
     * 操作人 ID
     */
    private String userId;

    /**
     * 操作人真实姓名
     */
    private String realName;

    /**
     * U8 同步状态(0:未同步/失败, 1:已同步)
     */
    private Integer u8Sync;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 逻辑删除标记(0:正常, 1:已删除)
     */
    private Boolean deleted;
}
