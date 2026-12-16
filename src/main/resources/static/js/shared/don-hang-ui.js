'use strict';
/*
 * Phần vẽ dùng chung cho đơn hàng (màn khách và màn chủ shop): tóm tắt tiền, bảng dòng hàng, thông tin giao, tiến trình.
 * Chỉ nhận dữ liệu đơn từ API (GET /api/don-hang/{id} hoặc /api/quan-tri/don-hang/{id}) rồi trả chuỗi HTML, không gọi server.
 */
const DH = (() => {
    const PAY_STATUS = { unpaid: ['Chưa thanh toán', 'warning'], paid: ['Đã thanh toán', 'success'], expired: ['Hết hạn thanh toán', 'danger'], refunded_outside: ['Đã hoàn tiền', 'info'] };
    const PAY_METHOD = { cod: 'Thanh toán khi nhận hàng (COD)', online: 'Thanh toán online (VNPay)' };

    const when = (d) => new Date(d).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' });
    const nextStep = (o) => {
        const refund = o.thanh_toan === 'refunded_outside' ? 'Cửa hàng đã xác nhận hoàn tiền.'
            : o.thanh_toan === 'paid' ? 'Bạn đã thanh toán; cửa hàng sẽ xử lý hoàn tiền theo điều kiện của đơn.'
            : 'Đơn chưa thu tiền, không phát sinh hoàn tiền.';
        if (o.trang_thai === 'delivery_failed') return `Giao hàng không thành công, kho đã nhận hàng hoàn. ${refund}`;
        if (['cancelled', 'rejected'].includes(o.trang_thai)) return `${o.trang_thai === 'cancelled' ? 'Đơn đã hủy.' : 'Cửa hàng đã từ chối đơn.'} ${refund}`;
        if (['delivered', 'completed'].includes(o.trang_thai)) return o.thanh_toan === 'refunded_outside'
            ? 'Đơn đã giao; cửa hàng đã xác nhận hoàn tiền.' : 'Đơn đã giao. Bạn có thể xem chi tiết và gửi khiếu nại nếu còn đủ điều kiện.';
        if (o.trang_thai === 'pending_payment') return 'Đơn chờ thanh toán online. Vui lòng thanh toán trước thời hạn.';
        if (o.trang_thai === 'pending_confirm') return o.phuong_thuc === 'cod'
            ? 'Cửa hàng sẽ xác nhận đơn sớm. Bạn trả tiền khi nhận hàng.' : 'Đã thanh toán online. Đơn đang chờ cửa hàng xác nhận.';
        if (['confirmed', 'picking'].includes(o.trang_thai)) return 'Cửa hàng đã xác nhận và đang chuẩn bị hàng.';
        if (o.trang_thai === 'shipped_out') return 'Đơn đã xuất kho, đang chờ giao hàng.';
        if (o.trang_thai === 'delivering') return o.phuong_thuc === 'cod'
            ? 'Đơn đang giao. Bạn thanh toán cho nhân viên khi nhận hàng.' : 'Đơn đang giao và đã thanh toán online.';
        return 'Theo dõi trạng thái và lịch sử trong chi tiết đơn hàng.';
    };

    // Tách thành phần ngày giờ theo Asia/Ho_Chi_Minh từ ISO UTC; chuỗi không hợp lệ thì trả null.
    const vnParts = (iso) => {
        if (!iso) return null;
        const d = new Date(iso);
        if (Number.isNaN(d.getTime())) return null;
        return Object.fromEntries(new Intl.DateTimeFormat('en-GB', {
            timeZone: 'Asia/Ho_Chi_Minh',
            hour: '2-digit', minute: '2-digit', second: '2-digit',
            day: '2-digit', month: '2-digit', year: 'numeric', hourCycle: 'h23'
        }).formatToParts(d).map((x) => [x.type, x.value]));
    };

    // Thời điểm ISO UTC -> "HH:mm:ss dd/MM/yyyy" giờ Việt Nam; không hợp lệ thì chuỗi rỗng.
    const thoiDiemVn = (iso) => {
        const p = vnParts(iso);
        return p ? `${p.hour}:${p.minute}:${p.second} ${p.day}/${p.month}/${p.year}` : '';
    };

    // Hạn thanh toán ISO UTC -> "HH:mm ngày dd/MM/yyyy" giờ Việt Nam; không có hạn thì chuỗi rỗng.
    const hanVn = (iso) => {
        const p = vnParts(iso);
        return p ? `${p.hour}:${p.minute} ngày ${p.day}/${p.month}/${p.year}` : '';
    };

    // Ảnh dòng hàng trong khung cố định: chưa có ảnh hoặc ảnh lỗi thì khung vẫn giữ chỗ và hiện chữ cái đầu.
    const thumb = (l, cls = '') => `<span class="ord-thumb${cls ? ` ${cls}` : ''}" aria-hidden="true">${esc((l.ten || '?').trim().charAt(0).toUpperCase())}${l.anh ? `<img src="${esc(l.anh)}" alt="">` : ''}</span>`;

    // Vừa bấm "Mua lại" (customer/don-hang.js để câu báo món không thêm được trong sessionStorage): hiện bằng toast rồi xóa.
    const baoMuaLai = () => {
        const bao = sessionStorage.getItem('ff_mua_lai_bao');
        if (!bao) return;
        sessionStorage.removeItem('ff_mua_lai_bao');
        toast(bao, 'error');
    };

    const payBadge = (s) => `<span class="badge badge-${(PAY_STATUS[s] || ['', ''])[1]}">${esc((PAY_STATUS[s] || [s])[0])}</span>`;

    const summary = (o) => `<div class="summary-list">
        <div class="summary-row"><span>Tạm tính</span><strong>${money(o.tam_tinh)}</strong></div>
        <div class="summary-row"><span>Phí giao hàng</span><strong>${Number(o.phi_ship) ? money(o.phi_ship) : 'Miễn phí'}</strong></div>
        ${Number(o.giam_voucher) ? `<div class="summary-row"><span>Giảm giá voucher</span><strong>-${money(o.giam_voucher)}</strong></div>` : ''}
        ${Number(o.giam_diem) ? `<div class="summary-row"><span>Giảm bằng điểm (${o.points_used || 0} điểm)</span><strong>-${money(o.giam_diem)}</strong></div>` : ''}
        <div class="summary-row total"><span>Tổng thanh toán</span><span>${money(o.tong_tien)}</span></div></div>`;

    const itemsTable = (o) => `<div class="table-wrap"><table class="data-table">
        <thead><tr><th>Sản phẩm</th><th>Đơn giá</th><th>Số lượng</th><th>Thành tiền</th></tr></thead>
        <tbody>${o.dong.map((i) => `<tr><td><strong>${esc(i.ten)}</strong><div class="small muted">${esc(i.sku)}</div></td>
            <td>${money(i.don_gia)}</td><td>${i.so_luong}</td><td><strong>${money(i.thanh_tien)}</strong></td></tr>`).join('')}</tbody></table></div>`;

    const delivery = (o) => `<div class="summary-list">
        <div class="summary-row"><span class="muted">Người nhận</span><strong>${esc(o.nguoi_nhan)} · ${esc(o.sdt)}</strong></div>
        <div class="summary-row"><span class="muted">Địa chỉ</span><span class="ta-right">${esc(o.dia_chi)}, ${esc(o.ten_vung)}</span></div>
        <div class="summary-row"><span class="muted">Thanh toán</span><span class="ta-right">${esc(PAY_METHOD[o.phuong_thuc])}<br>${payBadge(o.thanh_toan)}</span></div></div>`;

    const timeline = (o) => `<ul class="timeline">${[...o.lich_su].reverse().map((h) => `<li><strong>${esc((STATUS[h.trang_thai] || {}).label || h.trang_thai)}</strong>
        <span class="when">${when(h.thoi_diem)} · ${esc(h.nguoi_doi || 'Hệ thống')}</span>${h.ly_do ? `<div class="small">Lý do: ${esc(h.ly_do)}</div>` : ''}</li>`).join('')}</ul>`;

    return { when, hanVn, thoiDiemVn, thumb, baoMuaLai, nextStep, payBadge, summary, itemsTable, delivery, timeline };
})();
