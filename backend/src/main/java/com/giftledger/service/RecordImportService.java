package com.giftledger.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.common.BizException;
import com.giftledger.dto.ImportResultVO;
import com.giftledger.dto.RecordImportRow;
import com.giftledger.dto.RecordSaveRequest;
import com.giftledger.entity.Contact;
import com.giftledger.entity.GiftRecord;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.mapper.GiftRecordMapper;
import com.giftledger.security.PermissionGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 导入 Excel：一行一笔往来，逐条走「手工录入」那条路径。
 * 分两步走：先把整表校验一遍——字段对不对、有没有跟库里已入账的记录或本表其他行重复，
 * 任何一行不过关就整批不导（免得导到一半停在半截）；
 * 全部合格后，对象按「姓名 + 地址」复用或新建，记录调 RecordService.create，
 * 所以权限校验、字段归一、乐观锁与操作日志都跟人一条条点进去完全一致。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecordImportService {

    private final ContactMapper contactMapper;
    private final GiftRecordMapper recordMapper;
    private final ContactService contactService;
    private final RecordService recordService;
    private final OpLogService opLogService;

    /** 失败明细最多回传这么多条，免得一次导几千行把响应撑爆；计数不受此限 */
    private static final int MAX_FAILURES = 500;

    /** 判重键里各段之间的分隔符：控制字符不会出现在录入文本里 */
    private static final char SEP = (char) 1;

    public ImportResultVO importExcel(InputStream in, String fileName) {
        PermissionGuard.requireWritable();

        String lower = fileName == null ? "" : fileName.toLowerCase();
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            throw new BizException("只支持 .xlsx 或 .xls 文件");
        }

        BufferedInputStream bin = new BufferedInputStream(in);
        // 改扩展名冒充 Excel 的文件，EasyExcel 会当成空表读，提示成「表格里没有数据行」很误导，先看文件头
        checkExcelMagic(bin);
        List<Row> rows = readRows(bin);
        // 中间的空行不算数据行，也不参与校验
        rows.removeIf(row -> isBlank(row.data));

        ImportResultVO result = new ImportResultVO();
        result.setTotalRows(rows.size());

        // 判重的两本账：库里已入账的记录、本表前面已经判过的行
        DupContext dup = new DupContext(loadLibraryKeys());

        // 第一步：整表先校验一遍，只整形不写库
        List<PlannedRow> plans = new ArrayList<>();
        for (Row row : rows) {
            try {
                plans.add(planRow(row, dup));
            } catch (BizException e) {
                addFailure(result, row.rowNo, e.getMessage());
            } catch (Exception e) {
                log.warn("校验第 {} 行失败", row.rowNo, e);
                addFailure(result, row.rowNo, "校验失败：" + brief(e));
            }
        }
        result.setDuplicateRows(dup.duplicates);

        if (!result.getFailures().isEmpty()) {
            result.setAborted(true);
            opLogService.record(OpLogService.RECORD_IMPORT, "RECORD", null,
                    "导入中止：共 " + rows.size() + " 行，" + result.getFailedRows() + " 行不合格（其中重复 "
                            + dup.duplicates + " 行），未写入任何数据");
            return result;
        }

        // 第二步：全部合格，逐条按手工录入的方式落库
        Counter counter = new Counter();
        for (PlannedRow plan : plans) {
            try {
                commitRow(plan, counter);
            } catch (BizException e) {
                addFailure(result, plan.rowNo, e.getMessage());
            } catch (Exception e) {
                log.warn("写入第 {} 行失败", plan.rowNo, e);
                addFailure(result, plan.rowNo, "写入失败：" + brief(e));
            }
        }

        result.setCreatedRecords(counter.records);
        result.setCreatedContacts(counter.createdContacts);
        result.setReusedContacts(counter.reusedContacts);

        opLogService.record(OpLogService.RECORD_IMPORT, "RECORD", null,
                "导入 Excel：成功 " + counter.records + " 条，新建对象 " + counter.createdContacts
                        + " 个，复用对象 " + counter.reusedContacts + " 个，失败 " + result.getFailedRows() + " 条");
        return result;
    }

    /**
     * 第一步：把一行读成待导入的样子，只做校验与整形，不碰数据库写入。
     * 校验全在这里做完，所以整表通过之后再落库，基本不会有行中途失败。
     */
    private PlannedRow planRow(Row row, DupContext dup) {
        RecordImportRow data = row.data;
        PlannedRow plan = new PlannedRow(row.rowNo);

        plan.date = parseDate(data.getRecordDate());

        plan.name = trim(data.getContactName());
        if (!StringUtils.hasText(plan.name)) {
            throw new BizException("缺少往来对象");
        }
        checkLength(plan.name, 50, "往来对象");

        plan.address = trim(data.getContactAddress());
        checkLength(plan.address, 200, "对象地址");

        plan.kind = parseKind(data.getRecordKind());
        plan.amount = parseAmount(data.getAmount());

        plan.remark = trim(data.getRemark());
        checkLength(plan.remark, 500, "备注");

        if (RecordService.KIND_DEBT.equals(plan.kind)) {
            plan.debtSubType = parseDebtSubType(data.getDebtSubType());
        } else {
            plan.direction = trim(data.getDirection());
            if (!"收到".equals(plan.direction) && !"送出".equals(plan.direction)) {
                throw new BizException("方向只能填「收到」或「送出」");
            }
            plan.reason = trim(data.getReason());
            checkLength(plan.reason, 50, "事由");
            plan.category = trim(data.getGiftCategory());
            checkLength(plan.category, 20, "类型");
            plan.content = trim(data.getGiftContent());
            checkLength(plan.content, 200, "明细");
        }

        // 停用对象也在这里就查出来，否则整表校验过了，落库时才发现挂不上去
        Contact exist = findContact(plan.name, plan.address);
        if (exist != null && exist.getStatus() != null && exist.getStatus() == 0) {
            throw new BizException("对象「" + plan.name + " · " + plan.address + "」已停用，请先恢复启用");
        }

        // 判重：先看本表前面有没有同一笔，再跟库里已入账的记录比，命中就整批不导
        checkDuplicate(plan, dup);
        return plan;
    }

    /**
     * 判重键：对象（姓名 + 地址）+ 日期 + 记录类型 + 方向（借还看借还类型）+ 事由。
     * 带上方向是因为同一天给同一个人「送出」和「收到」是两笔真实账，不能当成重复。
     */
    private void checkDuplicate(PlannedRow plan, DupContext dup) {
        String key = dupKey(contactKey(plan.name, plan.address), plan.date, plan.kind, plan.direction,
                plan.debtSubType, plan.reason);

        Integer sameRow = dup.fileRows.get(key);
        if (sameRow != null) {
            dup.duplicates++;
            throw new BizException("和本表第 " + sameRow + " 行重复（同一对象、同一天、同一事由），请删掉多出来的一行");
        }
        if (dup.libraryKeys.contains(key)) {
            dup.duplicates++;
            throw new BizException("库里已有这笔（" + describe(plan) + "），确认要再记一笔请先改事由");
        }
        dup.fileRows.put(key, plan.rowNo);
    }

    /** 库里已入账记录的判重键集合；作废的记录不算账，不参与判重 */
    private Set<String> loadLibraryKeys() {
        Map<Long, String> contacts = new HashMap<>();
        for (Contact contact : contactMapper.selectList(new LambdaQueryWrapper<Contact>())) {
            contacts.put(contact.getId(), contactKey(contact.getName(), contact.getAddress()));
        }

        Set<String> keys = new HashSet<>();
        List<GiftRecord> records = recordMapper.selectList(
                new LambdaQueryWrapper<GiftRecord>().eq(GiftRecord::getStatus, 1));
        for (GiftRecord record : records) {
            String owner = contacts.get(record.getContactId());
            if (owner == null) {
                continue;
            }
            keys.add(dupKey(owner, record.getRecordDate(), record.getRecordKind(), record.getDirection(),
                    record.getDebtSubType(), record.getReason()));
        }
        return keys;
    }

    private String dupKey(String contactKey, LocalDate date, String kind, String direction,
                          String debtSubType, String reason) {
        String flow = RecordService.KIND_DEBT.equals(kind) ? debtSubType : direction;
        return contactKey + SEP + date + SEP + norm(kind) + SEP + norm(flow) + SEP + norm(reason);
    }

    private String contactKey(String name, String address) {
        return norm(name) + SEP + norm(address);
    }

    private String norm(String value) {
        return value == null ? "" : value.trim();
    }

    /** 报错时把这一笔说清楚：2023-05-01 张三 婚礼 送出 */
    private String describe(PlannedRow plan) {
        StringBuilder sb = new StringBuilder();
        sb.append(plan.date).append(' ').append(plan.name);
        if (StringUtils.hasText(plan.reason)) {
            sb.append(' ').append(plan.reason);
        }
        if (RecordService.KIND_DEBT.equals(plan.kind)) {
            if (StringUtils.hasText(plan.debtSubType)) {
                sb.append(' ').append(debtSubTypeText(plan.debtSubType));
            }
        } else if (StringUtils.hasText(plan.direction)) {
            sb.append(' ').append(plan.direction);
        }
        return sb.toString();
    }

    private String debtSubTypeText(String code) {
        switch (code) {
            case "lend":
                return "借出";
            case "collect":
                return "收回";
            case "borrow":
                return "借入";
            case "repay":
                return "偿还";
            default:
                return code;
        }
    }

    /** 第二步：校验都过了，照手工录入的方式落库 */
    private void commitRow(PlannedRow plan, Counter counter) {
        Long contactId = resolveContact(plan.name, plan.address, counter);

        RecordSaveRequest request = new RecordSaveRequest();
        request.setContactId(contactId);
        request.setRecordDate(plan.date);
        request.setRecordKind(plan.kind);
        request.setAmount(plan.amount);
        request.setRemark(StringUtils.hasText(plan.remark) ? plan.remark : null);

        if (RecordService.KIND_DEBT.equals(plan.kind)) {
            request.setDebtSubType(plan.debtSubType);
        } else {
            request.setDirection(plan.direction);
            request.setReason(StringUtils.hasText(plan.reason) ? plan.reason : null);
            request.setGiftCategory(StringUtils.hasText(plan.category) ? plan.category : null);
            request.setGiftContent(StringUtils.hasText(plan.content) ? plan.content : null);
        }

        recordService.create(request);
        counter.records++;
    }

    private Contact findContact(String name, String address) {
        return contactMapper.selectOne(new LambdaQueryWrapper<Contact>()
                .eq(Contact::getName, name)
                .eq(Contact::getAddress, address)
                .last("limit 1"));
    }

    /**
     * 对象按「姓名 + 地址」定位：已有的直接复用，没有就照手工建档的方式新建，
     * 这样导入不会绕过联系人的唯一性校验，也不会把记录挂到停用对象上。
     */
    private Long resolveContact(String name, String address, Counter counter) {
        Contact exist = findContact(name, address);
        if (exist != null) {
            if (exist.getStatus() != null && exist.getStatus() == 0) {
                throw new BizException("对象「" + name + " · " + address + "」已停用，请先恢复启用");
            }
            counter.reusedContacts++;
            return exist.getId();
        }

        Contact contact = new Contact();
        contact.setName(name);
        contact.setAddress(address);
        Long id = contactService.create(contact);
        counter.createdContacts++;
        return id;
    }

    /** .xlsx 是 zip（PK 开头），.xls 是 OLE 复合文档（D0 CF 11 E0 开头）；都不是就说明文件被改过扩展名 */
    private void checkExcelMagic(BufferedInputStream in) {
        byte[] head = new byte[8];
        int n;
        try {
            in.mark(8);
            n = in.read(head);
            in.reset();
        } catch (Exception e) {
            throw new BizException("文件读不出来，请重新选择");
        }
        boolean zip = n >= 2 && head[0] == 'P' && head[1] == 'K';
        boolean ole = n >= 4 && (head[0] & 0xFF) == 0xD0 && (head[1] & 0xFF) == 0xCF
                && (head[2] & 0xFF) == 0x11 && (head[3] & 0xFF) == 0xE0;
        if (!zip && !ole) {
            throw new BizException("这个文件不是真正的 Excel，可能是别的文件改了扩展名；请用「导出 Excel」的文件当模板");
        }
    }

    private List<Row> readRows(InputStream in) {
        List<Row> rows = new ArrayList<>();
        try {
            EasyExcel.read(in, RecordImportRow.class, new AnalysisEventListener<RecordImportRow>() {
                @Override
                public void invoke(RecordImportRow data, AnalysisContext context) {
                    // readRowHolder 的索引从 0 开始，加 1 才是 Excel 里看到的行号
                    rows.add(new Row(context.readRowHolder().getRowIndex() + 1, data));
                }

                @Override
                public void doAfterAllAnalysed(AnalysisContext context) {
                    // 读完即止，无需额外处理
                }
            }).sheet(0).doRead();
        } catch (Exception e) {
            log.warn("读取导入文件失败", e);
            throw new BizException("Excel 读取失败，请确认文件是本系统导出的格式（第一行是表头）");
        }
        if (rows.isEmpty()) {
            throw new BizException("表格里没有数据行");
        }
        return rows;
    }

    /** 计数与失败明细分开：明细最多留 MAX_FAILURES 条，失败行数始终是真实值 */
    private void addFailure(ImportResultVO result, int rowNo, String message) {
        result.setFailedRows(result.getFailedRows() + 1);
        if (result.getFailures().size() < MAX_FAILURES) {
            result.getFailures().add(new ImportResultVO.Failure(rowNo, message));
        }
    }

    private boolean isBlank(RecordImportRow row) {
        return !StringUtils.hasText(row.getRecordDate())
                && !StringUtils.hasText(row.getContactName())
                && !StringUtils.hasText(row.getContactAddress())
                && !StringUtils.hasText(row.getRecordKind())
                && !StringUtils.hasText(row.getDebtSubType())
                && !StringUtils.hasText(row.getDirection())
                && !StringUtils.hasText(row.getReason())
                && !StringUtils.hasText(row.getGiftCategory())
                && !StringUtils.hasText(row.getAmount())
                && !StringUtils.hasText(row.getGiftContent())
                && !StringUtils.hasText(row.getRemark());
    }

    /** 把空值显示成「（空）」，免得报错信息里冒出 null */
    private String text(String raw) {
        return StringUtils.hasText(raw) ? raw.trim() : "（空）";
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private void checkLength(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw new BizException(label + "超过 " + max + " 字，请精简后再导入");
        }
    }

    /** 记录类型：空按人情；导出里写的是「人情 / 借还」，也接受 gift / debt */
    private String parseKind(String raw) {
        String value = trim(raw);
        if (!StringUtils.hasText(value)) {
            return RecordService.KIND_GIFT;
        }
        if (value.contains("借还") || "debt".equalsIgnoreCase(value)) {
            return RecordService.KIND_DEBT;
        }
        if (value.contains("人情") || value.contains("往来") || "gift".equalsIgnoreCase(value)) {
            return RecordService.KIND_GIFT;
        }
        throw new BizException("记录类型只能填「人情」或「借还」，当前是：" + text(raw));
    }

    /** 借还子类型：导出里是中文，也接受内部编码 */
    private String parseDebtSubType(String raw) {
        String value = trim(raw);
        if ("借出".equals(value) || "lend".equalsIgnoreCase(value)) {
            return "lend";
        }
        if ("收回".equals(value) || "collect".equalsIgnoreCase(value)) {
            return "collect";
        }
        if ("借入".equals(value) || "borrow".equalsIgnoreCase(value)) {
            return "borrow";
        }
        if ("偿还".equals(value) || "repay".equalsIgnoreCase(value)) {
            return "repay";
        }
        throw new BizException("借还类型只能填「借出 / 收回 / 借入 / 偿还」，当前是：" + text(raw));
    }

    /** 日期：先去掉时间部分，再按规定格式解析；纯数字按 Excel 日期序列号换算 */
    private LocalDate parseDate(String raw) {
        String value = trim(raw);
        if (!StringUtils.hasText(value)) {
            throw new BizException("缺少日期");
        }
        int space = value.indexOf(' ');
        if (space > 0) {
            value = value.substring(0, space);
        }
        value = value.replace('/', '-').replace('.', '-');

        if (value.matches("\\d{4}-\\d{1,2}-\\d{1,2}")) {
            String[] parts = value.split("-");
            try {
                return LocalDate.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            } catch (Exception e) {
                throw new BizException("日期不存在：" + raw);
            }
        }
        if (value.matches("\\d+(\\.0+)?")) {
            long serial = (long) Double.parseDouble(value);
            if (serial > 0) {
                // Excel 的 1900 日期系统以 1899-12-30 为第 0 天
                return LocalDate.of(1899, 12, 30).plusDays(serial);
            }
        }
        throw new BizException("日期格式不对，请填 2022-11-22 这样的格式：" + raw);
    }

    /** 金额：允许带 ¥、￥、元和千分位逗号；空表示没记金额（实物这类） */
    private BigDecimal parseAmount(String raw) {
        String value = trim(raw).replaceAll("[,，¥￥元\\s]", "");
        if (!StringUtils.hasText(value)) {
            return null;
        }
        if (!value.matches("-?\\d+(\\.\\d{1,2})?")) {
            throw new BizException("金额不是有效数字：" + raw);
        }
        BigDecimal amount = new BigDecimal(value);
        if (amount.signum() < 0) {
            throw new BizException("金额不能是负数：" + raw);
        }
        if (amount.precision() > 12) {
            throw new BizException("金额超出范围：" + raw);
        }
        return amount;
    }

    private String brief(Exception e) {
        String message = e.getMessage();
        if (message == null || message.isEmpty()) {
            return "请检查这一行的内容";
        }
        return message.length() > 120 ? message.substring(0, 120) : message;
    }

    private static final class Row {
        private final int rowNo;
        private final RecordImportRow data;

        private Row(int rowNo, RecordImportRow data) {
            this.rowNo = rowNo;
            this.data = data;
        }
    }

    /** 一行校验通过后的待导入数据 */
    private static final class PlannedRow {
        private final int rowNo;
        private LocalDate date;
        private String name;
        private String address;
        private String kind;
        private BigDecimal amount;
        private String remark;
        private String debtSubType;
        private String direction;
        private String reason;
        private String category;
        private String content;

        private PlannedRow(int rowNo) {
            this.rowNo = rowNo;
        }
    }

    /** 判重底账：库里已入账记录的键，加上本表已经判过的行（键 → 首次出现的行号） */
    private static final class DupContext {
        private final Set<String> libraryKeys;
        private final Map<String, Integer> fileRows = new HashMap<>();
        private int duplicates;

        private DupContext(Set<String> libraryKeys) {
            this.libraryKeys = libraryKeys;
        }
    }

    private static final class Counter {
        private int records;
        private int createdContacts;
        private int reusedContacts;
    }
}

