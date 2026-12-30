package com.giftledger.controller;

import com.alibaba.excel.EasyExcel;
import com.giftledger.dto.RecordExportVO;
import com.giftledger.dto.RecordQuery;
import com.giftledger.service.RecordService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/records")
@RequiredArgsConstructor
public class ExportController {

    private final RecordService recordService;

    @GetMapping("/export")
    public void export(RecordQuery query, HttpServletResponse response) throws Exception {
        List<RecordExportVO> list = recordService.exportList(query);

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("UTF-8");
        // RFC 5987：filename 给老浏览器做 ASCII 兜底，filename*=UTF-8''… 才是中文真名
        String fileName = URLEncoder.encode("人情记录", StandardCharsets.UTF_8).replaceAll("\\+", "%20");
        response.setHeader("Content-Disposition",
                "attachment; filename=records.xlsx; filename*=UTF-8''" + fileName + ".xlsx");

        EasyExcel.write(response.getOutputStream(), RecordExportVO.class)
                .sheet("人情记录")
                .doWrite(list);
    }
}
