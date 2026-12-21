package com.group6.freshfruit.service.account;

import com.group6.freshfruit.config.ApiException;
import com.group6.freshfruit.dto.account.CreateAccountRequest;
import com.group6.freshfruit.dto.account.CreateShopAccountRequest;
import com.group6.freshfruit.repository.auth.UserRepository;
import com.group6.freshfruit.repository.auth.UserRepository.AdminAccount;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.group6.freshfruit.service.auth.AuthService;
import com.group6.freshfruit.service.auth.LoginSessionService;
import com.group6.freshfruit.service.auth.OtpService;

/**
 * Nghiệp vụ màn Admin "Tài khoản và phân quyền": tạo tài khoản có lời mời, khóa/mở khóa, đổi quyền, tạo chủ shop.
 * LUỒNG: templates/admin/account/tai-khoan.html + static/js/admin/tai-khoan.js -> AdminAccountController
 *        -> AdminAccountService -> UserRepository (users, roles, user_roles) + AuthService (lời mời có mật khẩu).
 *
 * LƯU Ý KHI SỬA:
 * - Không hàm nào trả password_hash hay token: mọi response lấy từ AdminAccount.
 * - Khóa tài khoản và đổi quyền phải kiểm "Admin hoạt động cuối cùng" TRONG transaction và trả 409,
 *   nếu không hai Admin có thể cùng hạ quyền nhau và hệ thống mất người quản trị.
 * - Sau khi commit mới gửi thư: gửi trước rồi rollback sẽ gửi mật khẩu cho tài khoản không tồn tại.
 * - Lời mời Admin gửi mật khẩu ngẫu nhiên đã được hash trong DB; không dùng OTP.
 * - Vai trò gán được: customer, staff, warehouse_staff, delivery_staff, field_staff. `shop_owner` chỉ qua
 *   taoTaiKhoanShop; `admin` không gán được qua API đổi quyền.
 * - Spec: .sdd/specs/feat-quan-ly-tai-khoan/SPEC.md.
 */
@Service
@Transactional
public class AdminAccountService {

    /** Vai trò được phép tạo/gán qua màn quản trị tài khoản. */
    static final Set<String> VAI_TRO_TAO_DUOC =
            Set.of("customer", "staff", "warehouse_staff", "delivery_staff", "field_staff");
    /** Chỉ gán được qua endpoint tạo tài khoản chủ shop. */
    static final String SHOP_OWNER = "shop_owner";
    static final String ADMIN = "admin";

    private final UserRepository users;
    private final AuthService auth;
    private final OtpService otp;
    private final LoginSessionService sessions;

    AdminAccountService(UserRepository users, AuthService auth, OtpService otp, LoginSessionService sessions) {
        this.users = users;
        this.auth = auth;
        this.otp = otp;
        this.sessions = sessions;
    }

    /** Trang một kết quả: danh sách đã lọc và tổng số dòng để vẽ phân trang. */
    public record TrangTaiKhoan(List<AdminAccount> dong, long tong, int trang, int kichThuoc) {}

    @Transactional(readOnly = true)
    public TrangTaiKhoan list(String tuKhoa, String vaiTro, String trangThai, int trang, int kichThuoc) {
        int size = Math.min(Math.max(kichThuoc, 1), 100);
        int page = Math.max(trang, 1);
        String key = blank(tuKhoa) ? null : tuKhoa.trim();
        String role = blank(vaiTro) ? null : vaiTro.trim();
        String status = blank(trangThai) ? null : trangThai.trim();
        List<AdminAccount> rows = users.search(key, role, status, size, (page - 1) * size);
        return new TrangTaiKhoan(rows, users.countSearch(key, role, status), page, size);
    }

    @Transactional(readOnly = true)
    public AdminAccount detail(long id) {
        return users.findForAdmin(id).orElseThrow(() -> ApiException.notFound("Không có tài khoản này."));
    }

    /**
     * Tạo tài khoản nhân viên/khách. Trả id và trạng thái gửi thư (không trả mã OTP).
     * Tài khoản ở `inactive` cho tới khi người được mời đặt mật khẩu.
     */
    public TaoKetQua create(CreateAccountRequest form) {
        if (!VAI_TRO_TAO_DUOC.contains(form.vaiTro())) {
            throw ApiException.invalid("vaiTro", "Chỉ tạo được tài khoản khách hàng hoặc nhân viên.");
        }
        // Nhân viên thuộc shop duy nhất; khách không gắn shop.
        Long shopId = "customer".equals(form.vaiTro()) ? null : users.shopId();
        var invite = auth.createAdminInvitation(shopId, form.hoTen().trim(), form.email().trim(),
                form.soDienThoai().trim(), form.vaiTro());
        boolean sent = guiLoiMoi(form.email().trim(), invite.matKhau());
        return new TaoKetQua(invite.userId(), "active", sent);
    }

    /** Tạo tài khoản chủ shop duy nhất; đã tồn tại ở bất kỳ trạng thái nào thì 409. */
    public TaoKetQua createShopOwner(CreateShopAccountRequest form) {
        if (users.hasShopOwner()) {
            throw ApiException.conflict(null, "Đã có tài khoản chủ shop, không tạo thêm.");
        }
        var invite = auth.createAdminInvitation(users.shopId(), form.hoTen().trim(), form.email().trim(),
                form.soDienThoai().trim(), SHOP_OWNER);
        boolean sent = guiLoiMoi(form.email().trim(), invite.matKhau());
        return new TaoKetQua(invite.userId(), "active", sent);
    }

    /** Kết quả ghi tài khoản: id, trạng thái sau khi lưu, đã gửi được thư mời hay chưa. */
    public record TaoKetQua(long id, String trangThai, boolean daGuiLoiMoi) {}

    /** Gửi lại mật khẩu lời mời cho tài khoản do Admin tạo; mật khẩu mới đã được hash trước khi gửi. */
    public TaoKetQua resendInvitation(long id, String actorEmail) {
        var account = detail(id);
        var invite = auth.resendAdminInvitation(id);
        boolean sent = guiLoiMoi(account.email(), invite.matKhau());
        return new TaoKetQua(id, account.trangThai(), sent);
    }

    /**
     * Khóa hoặc mở khóa. Chỉ chấp nhận hai cạnh `active → locked` và `locked → active`;
     * tài khoản `inactive` phải đi qua luồng đặt mật khẩu, không mở khóa ở đây.
     */
    public void changeStatus(long id, String trangThai, String actorEmail) {
        var account = detail(id);
        boolean lock = "locked".equals(trangThai);
        String from = lock ? "active" : "locked";
        if (!from.equals(account.trangThai())) {
            throw ApiException.conflict(null, lock
                    ? "Chỉ khóa được tài khoản đang hoạt động."
                    : "Chỉ mở khóa được tài khoản đang bị khóa.");
        }
        if (lock) chanTuKhoa(account, actorEmail);
        if (users.changeStatus(id, from, trangThai) == 0) {
            throw ApiException.conflict(null, "Tài khoản vừa đổi trạng thái, hãy tải lại.");
        }
        sessions.thuHoi(account.email());
    }

    /**
     * Đổi vai trò: thay toàn bộ vai trò bằng đúng một role đang hoạt động.
     * Không nhận `shop_owner` (tài khoản chủ shop tạo riêng) và không tự hạ quyền Admin.
     */
    public void changeRole(long id, String vaiTro, String actorEmail) {
        if (SHOP_OWNER.equals(vaiTro)) {
            throw ApiException.invalid("vaiTro", "Tài khoản chủ shop tạo ở mục riêng, không đổi quyền tại đây.");
        }
        if (!VAI_TRO_TAO_DUOC.contains(vaiTro) && !ADMIN.equals(vaiTro)) {
            throw ApiException.invalid("vaiTro", "Vai trò không hợp lệ.");
        }
        var account = detail(id);
        if (account.vaiTro().contains(ADMIN) && !ADMIN.equals(vaiTro)) {
            chanTuKhoa(account, actorEmail);
        }
        users.replaceRole(id, vaiTro);
        sessions.thuHoi(account.email());
    }

    /**
     * Chặn tự khóa/tự hạ quyền và việc làm mất Admin hoạt động cuối cùng.
     * `forUpdate` không cần vì câu đếm chạy trong transaction đã đọc khóa dòng users khi cập nhật;
     * hai request đồng thời vẫn có thể lọt nếu chưa có khóa — ghi lại là rủi ro đã biết trong SPEC.
     */
    private void chanTuKhoa(AdminAccount account, String actorEmail) {
        if (account.email().equals(actorEmail)) {
            throw ApiException.conflict(null, "Không thể khóa hoặc tự hạ quyền chính mình.");
        }
        if (account.vaiTro().contains(ADMIN) && users.countActiveWithRole(ADMIN) <= 1) {
            throw ApiException.conflict(null, "Đây là Admin hoạt động cuối cùng, không thể khóa hoặc hạ quyền.");
        }
    }

    /** Gửi email chứa mật khẩu lời mời. Gọi sau khi transaction đã commit (controller gọi service xong mới tới đây). */
    private boolean guiLoiMoi(String email, String password) {
        if (password == null) return false;
        return otp.send(email, password, "Tài khoản FreshFruit của bạn",
                "FreshFruit đã tạo tài khoản cho bạn. Mật khẩu đăng nhập là: " + password
                        + ". Hãy đăng nhập và đổi mật khẩu ngay. Nếu không phải bạn, hãy bỏ qua thư này.");
    }

    /** Vai trò có thể gán, cho ô chọn ở giao diện. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> assignableRoles() {
        return List.of(
                Map.of("ma", "customer", "ten", "Khách hàng"),
                Map.of("ma", "staff", "ten", "Nhân viên cửa hàng"),
                Map.of("ma", "warehouse_staff", "ten", "Nhân viên kho"),
                Map.of("ma", "delivery_staff", "ten", "Nhân viên giao hàng"),
                Map.of("ma", "field_staff", "ten", "Nhân viên hiện trường"));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
