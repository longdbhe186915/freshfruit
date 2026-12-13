'use strict';
/*
 * Phần vẽ dùng chung cho đơn hàng (màn khách và màn chủ shop): tóm tắt tiền, bảng dòng hàng, thông tin giao, tiến trình.
 * Chỉ nhận dữ liệu đơn từ API (GET /api/don-hang/{id} hoặc /api/quan-tri/don-hang/{id}) rồi trả chuỗi HTML, không gọi server.
 */
const DH = (() => {
    const PAY_STATUS = { unpaid: ['Chưa thanh toán', 'warning'], paid: ['Đã thanh toán', 'success'], expired: ['Hết hạn thanh toán', 'danger'], refunded_outside: ['Đã hoàn tiền', 'info'] };
    const PAY_METHOD = { cod: 'Thanh toán khi nhận hàng (COD)', online: 'Thanh toán online (VNPay)' };

    const when = (d) => new Date(d).toLocaleString('vi-VN');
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
        <div class="summary-row"><span class="muted">Ngày giao</span><span>${fmtDate(o.ngay_giao)}${o.khung_gio ? ' · ' + esc(o.khung_gio) : ''}</span></div>
        <div class="summary-row"><span class="muted">Thanh toán</span><span class="ta-right">${esc(PAY_METHOD[o.phuong_thuc])}<br>${payBadge(o.thanh_toan)}</span></div></div>`;

    const timeline = (o) => `<ul class="timeline">${[...o.lich_su].reverse().map((h) => `<li><strong>${esc((STATUS[h.trang_thai] || {}).label || h.trang_thai)}</strong>
        <span class="when">${when(h.thoi_diem)} · ${esc(h.nguoi_doi || 'Hệ thống')}</span>${h.ly_do ? `<div class="small">Lý do: ${esc(h.ly_do)}</div>` : ''}</li>`).join('')}</ul>`;

    return { when, payBadge, summary, itemsTable, delivery, timeline };
})();
