'use strict';
/*
 * Trang điểm thưởng (templates/customer/account/diem-thuong.html).
 * LUỒNG: GET /api/ho-so/diem -> thẻ số dư + quy tắc; GET /api/ho-so/diem/lich-su -> bảng cộng/trừ/hoàn.
 * Chỉ đọc. Điểm thật do server ghi trong loyalty_transactions (bảng bất biến), không bao giờ sửa từ trình duyệt.
 */
(() => {
    const LOAI = {
        earn: ['Cộng điểm từ đơn', 'success'],
        redeem: ['Dùng điểm khi thanh toán', 'warning'],
        refund_on_cancel: ['Hoàn điểm do hủy đơn', 'info'],
        adjust: ['Điều chỉnh', 'info']
    };

    function stats(s) {
        const multiplier = Number(s.hangThanhVien.heSo).toLocaleString('vi-VN', {
            minimumFractionDigits: 1, maximumFractionDigits: 2
        });
        $('#pointStats').innerHTML = `
            <div class="card stat-card"><div><div class="value">${num(s.soDu)}</div><div class="label">Điểm khả dụng${s.soDu < 0 ? ' · cần tích bù' : ''}</div></div></div>
            <div class="card stat-card"><div><div class="value">${num(s.daTich)}</div><div class="label">Đã tích lũy</div></div></div>
            <div class="card stat-card"><div><div class="value">${num(s.daDung)}</div><div class="label">Đã dùng</div></div></div>
            <div class="card stat-card"><div><div class="value">${esc(s.hangThanhVien.ten)}</div><div class="label">Hạng thành viên · x${multiplier}</div>
                <div class="label">Điểm xét hạng: ${num(s.diemXetHang)}</div></div></div>
            <div class="card stat-card"><div><div class="value">${s.tranPhanTram}%</div><div class="label">Trần giảm tối đa mỗi đơn</div></div></div>`;
        $('#pointRule').textContent =
            `Cứ ${money(s.diemMoiVnd)} hàng hoàn tất được 1 điểm · 1 điểm = ${money(s.vndMoiDiem)} khi thanh toán.`;
    }

    function history(rows) {
        const body = $('#pointHistory');
        if (!rows.length) { body.innerHTML = '<tr><td colspan="4" class="empty-state">Chưa có giao dịch điểm nào.</td></tr>'; return; }
        body.innerHTML = rows.map((r) => {
            const [ten, kind] = r.loai === 'adjust' && r.order_id && Number(r.diem) < 0
                ? ['Thu hồi điểm do hoàn hàng', 'warning']
                : LOAI[r.loai] || [r.loai, 'info'];
            const don = r.ma_don ? `<a href="/don-hang-cua-toi/${r.order_id}">${esc(r.ma_don)}</a>` : '—';
            return `<tr><td>${esc(r.thoi_diem)}</td><td><span class="badge badge-${kind}">${esc(ten)}</span></td>
                <td>${don}</td><td class="ta-right"><strong>${r.diem > 0 ? '+' : ''}${num(r.diem)}</strong></td></tr>`;
        }).join('');
    }

    async function draw() {
        const [s, h] = await Promise.all([
            fetch('/api/ho-so/diem').then((r) => r.json()),
            fetch('/api/ho-so/diem/lich-su').then((r) => r.json())
        ]);
        stats(s);
        history(h.lichSu);
    }

    draw().catch((err) => toast(err.message, 'error'));
})();
