package com.giftledger;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.giftledger.mapper")
public class GiftLedgerApplication {

    public static void main(String[] args) {
        SpringApplication.run(GiftLedgerApplication.class, args);
    }
}
