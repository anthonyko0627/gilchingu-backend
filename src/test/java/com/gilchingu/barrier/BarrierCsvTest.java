package com.gilchingu.barrier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class BarrierCsvTest {

    @Test
    void 따옴표와_BOM_을_처리한다() {
        String csv = "﻿type,place_name,latitude,longitude,detail,available\r\n"
                + "ELEVATOR,\"평촌역 1번 출구, 엘리베이터\",37.3943,126.9637,\"지상 \"\"대합실\"\"\",true\n"
                + "curb,관평로 횡단보도,37.3912,126.9619,,\n"
                + "LADDER,이상한 종류,37.39,126.96,,true\n"
                + "STAIRS,칸 부족,37.39\n";
        BarrierCsv.Parsed parsed = BarrierCsv.parse(csv);
        assertEquals(2, parsed.rows().size());
        assertEquals("평촌역 1번 출구, 엘리베이터", parsed.rows().get(0).placeName());
        assertEquals("지상 \"대합실\"", parsed.rows().get(0).detail());
        assertEquals(BarrierType.CURB, parsed.rows().get(1).type());
        assertEquals(true, parsed.rows().get(1).available());
        assertEquals(2, parsed.errors().size());
        assertEquals(4, parsed.errors().get(0).line());
    }

    @Test
    void 머리글이_다르면_읽지_않는다() {
        BarrierCsv.Parsed parsed = BarrierCsv.parse("종류,이름\nSTAIRS,계단\n");
        assertFalse(parsed.errors().isEmpty());
        assertEquals(0, parsed.rows().size());
    }
}
