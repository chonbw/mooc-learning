package com.tianji.promotion.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CodeUtilTest {

    @Test
    void testCodeUtil() {
        for (int i = 4000; i < 10000; i++) {
            String s = CodeUtil.generateCode(i, 1000);
            System.out.println("code = " + s);
            long l = CodeUtil.parseCode(s);
            System.out.println("num = " + l);
        }
    }

}