package com.group6.freshfruit.service.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.account.CreateAccountRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.auth.UserRepository.AdminAccount;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import com.group6.freshfruit.dto.account.CreateShopAccountRequest;
import com.group6.freshfruit.service.auth.AuthService;
import com.group6.freshfruit.service.auth.LoginSessionService;
import com.group6.freshfruit.service.auth.OtpService;

/** Quy tắc quản trị tài khoản: Admin cuối cùng, tài khoản chờ kích hoạt, role không hợp lệ. */
@ExtendWith(MockitoExtension.class)
class AdminAccountServiceTest {

    @Mock UserRepository users;
    @Mock AuthService auth;
    @Mock OtpService otp;
    @Mock LoginSessionService sessions;
    @InjectMocks AdminAccountService service;

    private static AdminAccount account(long id, String email, String role, String status) {
        return new AdminAccount(id, "Người " + id, email, "090000000" + id, role, status, true, "2026-12-01");
    }

    @Test
    void chiGanDuocRoleTrongDanhSachChoPhep() {
        var shopOwner = assertThrows(ApiException.class, () -> service.changeRole(2, "shop_owner", "admin@a.vn"));
        assertEquals(HttpStatus.BAD_REQUEST, shopOwner.status());
        var unknown = assertThrows(ApiException.class, () -> service.changeRole(2, "giam_doc", "admin@a.vn"));
        assertEquals(HttpStatus.BAD_REQUEST, unknown.status());
        verify(users, never()).replaceRole(anyLong(), anyString());
    }

    @Test
    void doiQuyenHopLeThuHoiPhienDangMo() {
        when(users.findForAdmin(2)).thenReturn(java.util.Optional.of(account(2, "nhanvien@a.vn", "staff", "active")));
        service.changeRole(2, "warehouse_staff", "admin@a.vn");
        verify(users).replaceRole(2, "warehouse_staff");
        verify(sessions).thuHoi("nhanvien@a.vn");
    }

    @Test
    void khongTuHaQuyenChinhMinh() {
        when(users.findForAdmin(1)).thenReturn(java.util.Optional.of(account(1, "admin@a.vn", "admin", "active")));
        var error = assertThrows(ApiException.class, () -> service.changeRole(1, "staff", "admin@a.vn"));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(users, never()).replaceRole(anyLong(), anyString());
    }

    @Test
    void khongHaQuyenAdminHoatDongCuoiCung() {
        when(users.findForAdmin(3)).thenReturn(java.util.Optional.of(account(3, "admin2@a.vn", "admin", "active")));
        when(users.countActiveWithRole("admin")).thenReturn(1L);
        var error = assertThrows(ApiException.class, () -> service.changeRole(3, "staff", "admin@a.vn"));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void chiKhoaDuocTaiKhoanDangHoatDong() {
        when(users.findForAdmin(4)).thenReturn(java.util.Optional.of(account(4, "cho@a.vn", "staff", "inactive")));
        var error = assertThrows(ApiException.class, () -> service.changeStatus(4, "locked", "admin@a.vn"));
        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(users, never()).changeStatus(anyLong(), anyString(), anyString());
    }

    @Test
    void khoaThanhCongThuHoiPhien() {
        when(users.findForAdmin(5)).thenReturn(java.util.Optional.of(account(5, "khoa@a.vn", "customer", "active")));
        when(users.changeStatus(5, "active", "locked")).thenReturn(1);
        service.changeStatus(5, "locked", "admin@a.vn");
        verify(sessions).thuHoi("khoa@a.vn");
    }

    @Test
    void chiMoKhoaDuocTaiKhoanDangBiKhoa() {
        when(users.findForAdmin(6)).thenReturn(java.util.Optional.of(account(6, "mo@a.vn", "staff", "active")));
        var error = assertThrows(ApiException.class, () -> service.changeStatus(6, "active", "admin@a.vn"));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void taoTaiKhoanChiNhanRoleKhachVaNhanVien() {
        var form = new CreateAccountRequest("Người Mới", "moi@a.vn", "0912345678", "admin");
        var error = assertThrows(ApiException.class, () -> service.create(form));
        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(auth, never()).createAdminInvitation(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void taoTaiKhoanKhachKhongGanShop() {
        var form = new CreateAccountRequest("Người Mới", "moi@a.vn", "0912345678", "customer");
        when(auth.createAdminInvitation(null, "Người Mới", "moi@a.vn", "0912345678", "customer"))
                .thenReturn(new AuthService.LoiMoi(11, "MatKhauNgauNhien!9"));
        when(otp.send(eq("moi@a.vn"), eq("MatKhauNgauNhien!9"), anyString(), anyString())).thenReturn(false);
        var kq = service.create(form);
        assertEquals(11, kq.id());
        assertEquals("active", kq.trangThai());
        assertEquals(false, kq.daGuiLoiMoi());
    }

    @Test
    void guiMailThatBaiVanBaoTrangThaiGửiThatBai() {
        var form = new CreateAccountRequest("Người Mới", "moi@a.vn", "0912345678", "customer");
        when(auth.createAdminInvitation(null, "Người Mới", "moi@a.vn", "0912345678", "customer"))
                .thenReturn(new AuthService.LoiMoi(11, "MatKhauNgauNhien!9"));
        when(otp.send(anyString(), anyString(), anyString(), anyString())).thenReturn(false);
        var kq = service.create(form);
        assertEquals(11, kq.id());
        assertEquals("active", kq.trangThai());
        assertEquals(false, kq.daGuiLoiMoi());
    }

    @Test
    void resendTraLaiTrangThaiGuiThatBai() {
        var account = account(12, "moi2@a.vn", "staff", "active");
        when(users.findForAdmin(12)).thenReturn(java.util.Optional.of(account));
        when(auth.resendAdminInvitation(12)).thenReturn(new AuthService.LoiMoi(12, "MatKhauMoi!9"));
        when(otp.send(eq("moi2@a.vn"), eq("MatKhauMoi!9"), anyString(), anyString())).thenReturn(false);
        var kq = service.resendInvitation(12, "admin@a.vn");
        assertEquals(12, kq.id());
        assertEquals("active", kq.trangThai());
        assertEquals(false, kq.daGuiLoiMoi());
    }

    @Test
    void daCoChuShopThiKhongTaoThem() {
        when(users.hasShopOwner()).thenReturn(true);
        var form = new com.group6.freshfruit.dto.account.CreateShopAccountRequest("Chủ Shop", "shop@a.vn", "0912345678");
        var error = assertThrows(ApiException.class, () -> service.createShopOwner(form));
        assertEquals(HttpStatus.CONFLICT, error.status());
    }

    @Test
    void danhSachChiTraDuLieuKhongCoMatKhau() {
        when(users.search(null, null, null, 10, 0)).thenReturn(List.of(account(1, "a@a.vn", "customer", "active")));
        when(users.countSearch(null, null, null)).thenReturn(1L);
        var trang = service.list(null, " ", null, 1, 10);
        assertEquals(1, trang.dong().size());
        assertEquals(1L, trang.tong());
    }
}
