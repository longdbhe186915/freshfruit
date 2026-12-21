package com.group6.freshfruit.service.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.account.AddressRequest;
import com.group6.freshfruit.repository.account.AddressRepository;
import com.group6.freshfruit.repository.auth.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

class AddressServiceTest {
    private final AddressRepository addresses = mock(AddressRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final AddressService service = new AddressService(addresses, users);
    private static final String EMAIL = "customer@example.test";

    @ParameterizedTest
    @ValueSource(strings = {"12", " 12A ", "12/3", "Số nhà 12", "12 đường", "Phố Huế", "12 .."})
    void rejectsIncompleteLineBeforeAppendingWardForBothCreateAndUpdate(String line) {
        when(users.userId(EMAIL)).thenReturn(Optional.of(7L));
        var request = new AddressRequest("Lan", "0912345678", line, null, "1", "4");
        var createError = assertThrows(ApiException.class, () -> service.create(request, EMAIL));
        var updateError = assertThrows(ApiException.class, () -> service.update(8L, request, EMAIL));
        for (var error : List.of(createError, updateError)) {
            assertEquals(HttpStatus.BAD_REQUEST, error.status());
            assertEquals("dia_chi", error.field());
        }
        verifyNoInteractions(addresses);
    }

    @ParameterizedTest
    @ValueSource(strings = {"12 Phố Huế", "12A Phố Huế", "12/3 đường Láng", "Thôn Đông", "12 đường 3/2"})
    void savesFullLineWithWardAndOwner(String line) {
        when(users.userId(EMAIL)).thenReturn(Optional.of(7L));
        when(addresses.zones()).thenReturn(List.of(Map.of("id", 10L, "ten", "Phường Ba Đình")));
        String full = line + ", Phường Ba Đình, Hà Nội";
        when(addresses.update(7L, 8L, "Lan", "0912345678", full, 10L)).thenReturn(1);
        service.update(8L, new AddressRequest("Lan", "0912345678", line, null, "1", "4"), EMAIL);
        verify(addresses).update(7L, 8L, "Lan", "0912345678", full, 10L);
    }
}
