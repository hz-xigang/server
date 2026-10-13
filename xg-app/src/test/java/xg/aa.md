已将后端控制器路由更新为同时兼容支持 `/api/stock/check/add` 与 `/api/stock/check`，并完成全模块编译验证（**BUILD SUCCESS**）。

以下是整理好的**盘点模块前端接口文档**，重点补充了 `add` 方法的详细调用规范：

---

# WMS 库位盘点模块 - 前端接口文档

## 一、通用说明

- **Base URL**：`/api/stock/check`
- **请求头 (Headers)**：需携带认证 Token（如 `Authorization: Bearer <token>`）
- **通用响应结构**：
```json
{
  "code": 10000,
  "message": "操作成功",
  "data": {}
}
```
> `code === 10000` 表示操作成功，其他状态码均为业务异常，前端直接使用 `message` 字段进行 Toast 提示即可。

---

## 二、接口详情

### 1. 新增/提交库位盘点 (`add`)
- **接口功能**：PDA 扫描库位后，连续扫描库位内的箱标签条码，最后点击“提交盘点”生成该库位的盘点记录。
- **请求方式**：`POST`
- **请求路径**：
    - **推荐路径**：`/api/stock/check/add`
    - *兼容路径*：`/api/stock/check`
- **Content-Type**：`application/json`

#### 请求参数 (Body)

| 参数名 | 类型 | 必填 | 说明 | 示例值 |
| :--- | :--- | :---: | :--- | :--- |
| **locCode** | String | **是** | 扫描的数字化库位编码 | `"A-01-02"` |
| **tagNos** | Array\<String\> | **是** | 扫描到的箱标签条码列表（不可为空） | `["2610130001", "2610130002"]` |
| **warehouseCode** | String | 否 | 仓库编码（若不传后端默认使用 `"01"`） | `"01"` |
| **locId** | String | 否 | 库位主键 ID（若前端能获取可传） | `"loc_001"` |
| **remark** | String | 否 | 盘点备注说明 | `"日常抽盘"` |

#### 请求体示例
```json
{
  "locCode": "A-01-02",
  "warehouseCode": "01",
  "tagNos": [
    "2610130001",
    "2610130002"
  ],
  "remark": "A区库位盘点"
}
```

#### 响应示例
```json
{
  "code": 10000,
  "message": "操作成功",
  "data": "PD202610130001"
}
```
> **返回值说明**：`data` 字段为后端自动生成的唯一盘点单号（格式如 `PD202610130001`）。

---

### 2. 分页查询盘点主记录 (`page`)
- **接口功能**：Web 管理端分页检索已提交的盘点主记录列表。
- **请求方式**：`POST`
- **请求路径**：`/api/stock/check/page`
- **Query 参数**：

| 参数名 | 类型 | 必填 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| **page** | Number | 否 | 1 | 当前页码 |
| **size** | Number | 否 | 15 | 每页显示条数 |

#### 请求体 (Body)

| 参数名 | 类型 | 必填 | 说明 | 示例值 |
| :--- | :--- | :---: | :--- | :--- |
| **no** | String | 否 | 盘点单号（支持模糊搜索） | `"PD2026"` |
| **locCode** | String | 否 | 库位编码（支持模糊搜索） | `"A-01"` |
| **warehouseCode** | String | 否 | 仓库编码（精确匹配） | `"01"` |
| **startDate** | String | 否 | 开始日期（格式：`yyyy-MM-dd`） | `"2026-10-01"` |
| **endDate** | String | 否 | 结束日期（格式：`yyyy-MM-dd`） | `"2026-10-13"` |

#### 响应示例
```json
{
  "code": 10000,
  "message": "操作成功",
  "data": {
    "total": 1,
    "records": [
      {
        "id": "197821635489123456",
        "receiptNo": "PD202610130001",
        "warehouseCode": "01",
        "locCode": "A-01-02",
        "tagCount": 2,
        "qty": 100.0,
        "userId": "u_1001",
        "username": "张三",
        "createTime": "2026-10-13 15:30:00",
        "remark": "日常抽盘"
      }
    ]
  }
}
```

---

### 3. 查询指定单据条码明细 (`listTags`)
- **接口功能**：查看某个盘点记录下具体扫描了哪些条码。
- **请求方式**：`GET`
- **请求路径**：`/api/stock/check/tags/{id}`

#### 路径参数 (Path)

| 参数名 | 类型 | 必填 | 说明 |
| :--- | :--- | :---: | :--- |
| **id** | String | **是** | 盘点记录主表 ID（即主表列表中的 `id` 字段） |

#### 响应示例
```json
{
  "code": 10000,
  "message": "操作成功",
  "data": [
    {
      "id": "tag_rec_001",
      "pId": "197821635489123456",
      "tagNo": "2610130001",
      "inventoryCode": "INV-A01",
      "customerCode": "CUST-888",
      "inventoryName": "不锈钢法兰盘",
      "specs": "DN100-PN16",
      "qty": 50.0,
      "u8Batch": "BATCH20261001",
      "createTime": "2026-10-13 15:30:00"
    }
  ]
}
```

---

### 4. 导出 U8 核对 Excel (`export`)
- **接口功能**：直接下载该盘点单的 Excel 文件（`.xls` 格式），供拿去与 U8 账面核对。
- **请求方式**：`GET`
- **请求路径**：
    - 路径参数方式：`/api/stock/check/export/{id}`
    - Query 参数方式：`/api/stock/check/export?id={id}`
- **参数说明**：`id` 可传主键 ID，也可直接传单号 `receiptNo`。

#### Excel 内容规则
- **表头信息**：`盘点单号: {receiptNo}    库位: {locCode}    日期: {yyyy-MM-dd}`
- **明细表格列**：
  | 存货名称 | 客户编码 | 规格型号 | 数量 |
  | :--- | :--- | :--- | :--- |

#### 前端下载调用示例
```javascript
// 浏览器直接下载：
window.open(`/api/stock/check/export/${id}`);
```

---

## 三、PDA 与 Web 端开发注意事项

1. **库位状态校验**：若扫描的库位在库位档案中为“禁用”，后端会拦截并抛出提示：`该库位已禁用`。
2. **条码自动去重**：PDA 重复扫描同一条码无需担心，后端已做自动去重处理。
3. **物料信息自动填充**：PDA 端无需手工录入存货名称、规格或数量，提交条码号后后端会自动从条码档案中匹配带出。