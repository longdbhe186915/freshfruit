package com.group6.freshfruit.service.farm;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FarmRulesTest {
    @Test void matchesWholeGroup() {
        assertTrue(FarmService.matchesGroup("Dưa lưới Nhật", "DƯA  LƯỚI · Vụ hè"));
        assertFalse(FarmService.matchesGroup("Dưa hấu", "Dưa lưới · Vụ hè"));
        assertFalse(FarmService.matchesGroup("Cam", "Ca · Vụ hè"));
        assertFalse(FarmService.matchesGroup("Cam", "Cam"));
    }

    @Test void lossRequiresPhotoAndSeverityOrLatestFailure() {
        Map<String,Object> photo = Map.of("photos",List.of("photo.jpg"));
        Map<String,Object> failed = Map.of("note","[Không thể khắc phục] cây chết");
        assertFalse(FarmLogService.lossCandidate("[Nghiêm trọng]",List.of(failed)));
        assertFalse(FarmLogService.lossCandidate("[Nhẹ]",List.of(photo)));
        assertTrue(FarmLogService.lossCandidate("[Nghiêm trọng] Héo",List.of(photo)));
        assertTrue(FarmLogService.lossCandidate("[Nhẹ]",List.of(photo,failed)));
        assertFalse(FarmLogService.lossCandidate("[Nhẹ]",List.of(photo,failed,Map.of("note","[Cập nhật] đã hồi phục"))));
    }
}
