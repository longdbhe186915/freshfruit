'use strict';
/*
 * Cổng FreshFruit Pay (mô phỏng) (templates/customer/payment/cong-gia-lap.html). Không trừ tiền thật.
 * LUỒNG:
 *   tải trang -> GET /api/thanh-toan/ket-qua?ma=  nhận {ma_don, so_tien, trang_thai_gd, han, han_thanh_toan (ISO), ...}
 *             -> đếm ngược tới han_thanh_toan (setInterval); hết giờ thì tắt hai nút, server vẫn tự kiểm hạn.
 *   bấm nút   -> POST /api/thanh-toan/gia-lap/{ma} gửi {ket_qua: 'thanh_cong' | 'that_bai'}, nhận {hanh_dong}
 *             -> chuyển sang /thanh-toan/ket-qua?ma= (trang kết quả đọc lại từ DB, không tin JS).
 */
(() => {
    const root = $('#gatewayRoot');
    const ma = new URLSearchParams(location.search).get('ma');
    const fmtHan = (s) => (s ? `${s.slice(11, 16)} ngày ${s.slice(8, 10)}/${s.slice(5, 7)}/${s.slice(0, 4)}` : '');
    const ketQuaUrl = () => `/thanh-toan/ket-qua?ma=${encodeURIComponent(ma)}`;
    const buttons = () => root.querySelectorAll('[data-ket-qua]');

    async function load() {
        if (!ma) return show('<div class="notice notice-danger">Thiếu mã giao dịch.</div>');
        const res = await fetch(`/api/thanh-toan/ket-qua?ma=${encodeURIComponent(ma)}`);
        const gd = await res.json().catch(() => null);
        if (!res.ok) return show(`<div class="notice notice-danger">${esc(gd?.message || 'Không tải được giao dịch.')}</div>`);
        if (gd.trang_thai_gd !== 'created' && gd.trang_thai_gd !== 'expired') {
            return show(`<div class="notice notice-info">Giao dịch này đã có kết quả.</div>
                <a class="btn btn-primary mt-16" href="${ketQuaUrl()}">Xem kết quả</a>`);
        }
        show(`<div class="summary-list">
                <div class="summary-row"><span class="muted">Mã giao dịch</span><strong>${esc(gd.ma_giao_dich)}</strong></div>
                <div class="summary-row"><span class="muted">Đơn hàng</span><strong>${esc(gd.ma_don)}</strong></div>
                <div class="summary-row"><span class="muted">Hạn thanh toán</span><strong>${esc(fmtHan(gd.han))}</strong></div>
                <div class="summary-row"><span class="muted">Còn lại</span><strong id="gwCountdown"></strong></div>
                <div class="summary-row total"><span>Số tiền</span><span>${money(gd.so_tien)}</span></div>
            </div>
            <p class="small muted mt-16">Mô phỏng: chọn kết quả bạn muốn thử. Không có tiền thật được chuyển.</p>
            <div class="mt-16 row row-wrap">
                <button class="btn btn-primary" type="button" data-ket-qua="thanh_cong">Thanh toán thành công</button>
                <button class="btn btn-outline" type="button" data-ket-qua="that_bai">Thanh toán thất bại</button>
            </div>`);
        countdown(gd.han_thanh_toan);
    }

    // Đếm ngược tới hạn; về 0 thì tắt nút. Chỉ để khách thấy, server từ chối nếu đã quá hạn.
    function countdown(iso) {
        const han = iso ? new Date(iso).getTime() : 0;
        const tick = () => {
            const left = han - Date.now();
            if (left <= 0) {
                $('#gwCountdown').textContent = 'Đã hết hạn';
                buttons().forEach((b) => { b.disabled = true; });
                clearInterval(timer);
                return;
            }
            const s = Math.floor(left / 1000);
            $('#gwCountdown').textContent = `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
        };
        const timer = setInterval(tick, 1000);
        tick();
    }

    function show(body) {
        root.innerHTML = `<section class="card"><div class="card-header"><h3>FreshFruit Pay (mô phỏng)</h3></div>
            <div class="card-body">${body}</div></section>`;
    }

    root.addEventListener('click', async (e) => {
        const button = e.target.closest('[data-ket-qua]');
        if (!button) return;
        buttons().forEach((b) => { b.disabled = true; });
        try {
            await postJson(`/api/thanh-toan/gia-lap/${encodeURIComponent(ma)}`, { ket_qua: button.dataset.ketQua });
            location.href = ketQuaUrl();
        } catch (err) {
            toast(err.message, 'error');
            buttons().forEach((b) => { b.disabled = false; });
        }
    });

    load();
})();
