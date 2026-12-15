'use strict';
/*
 * Trang thanh toán VNPay (templates/customer/payment/cong-gia-lap.html, route /thanh-toan/vnpay?ma=).
 * LUỒNG:
 *   tải trang     -> GET /api/thanh-toan/ket-qua?ma=  nhận {ma_don, so_tien, trang_thai_gd, han, han_thanh_toan (ISO),
 *                    ...} -> đếm ngược tới han_thanh_toan; hết giờ thì tắt nút, server vẫn tự kiểm hạn.
 *   Thanh toán    -> POST /api/thanh-toan/vnpay/{ma} nhận {url} (đã ký) -> chuyển sang VNPay.
 *                    VNPay trả về /thanh-toan/vnpay-tra-ve (server kiểm chữ ký, ghi kết quả) -> /thanh-toan/ket-qua?ma=.
 *   Hủy thanh toán -> hỏi lại ngay trên trang, khách đồng ý thì POST /api/don-hang/{don_hang_id}/huy {ly_do}
 *                    (cùng đường hủy đơn ở chi tiết đơn: nhả hàng, hoàn điểm) -> /don-hang-cua-toi/{id}: đơn "Đã hủy", có nút Mua lại.
 *                    Đơn đã hủy hoặc không còn chờ thanh toán thì trang chỉ báo và đưa link xem đơn.
 * Đã bỏ nút "Giả lập thanh toán thất bại" (15/12); endpoint POST /api/thanh-toan/gia-lap/{ma} phía server vẫn để nguyên.
 */
(() => {
    const root = $('#gatewayRoot');
    const ma = new URLSearchParams(location.search).get('ma');
    const fmtHan = (s) => (s ? `${s.slice(11, 16)} ngày ${s.slice(8, 10)}/${s.slice(5, 7)}/${s.slice(0, 4)}` : '');
    const ketQuaUrl = () => `/thanh-toan/ket-qua?ma=${encodeURIComponent(ma)}`;
    const buttons = () => root.querySelectorAll('[data-action]');
    let donHangId = null;

    async function load() {
        if (!ma) return show('<div class="notice notice-danger">Thiếu mã giao dịch.</div>');
        const res = await fetch(`/api/thanh-toan/ket-qua?ma=${encodeURIComponent(ma)}`);
        const gd = await res.json().catch(() => null);
        if (!res.ok) return show(`<div class="notice notice-danger">${esc(gd?.message || 'Không tải được giao dịch.')}</div>`);
        if (gd.trang_thai_gd !== 'created' && gd.trang_thai_gd !== 'expired') {
            return show(`<div class="notice notice-info">Giao dịch này đã có kết quả.</div>
                <a class="btn btn-primary mt-16" href="${ketQuaUrl()}">Xem kết quả</a>`);
        }
        donHangId = Number(gd.don_hang_id);
        if (gd.trang_thai_don && gd.trang_thai_don !== 'pending_payment') {
            return show(`<div class="notice notice-info">Đơn ${esc(gd.ma_don)} không còn chờ thanh toán.</div>
                <a class="btn btn-primary mt-16" href="/don-hang-cua-toi/${donHangId}">Xem đơn hàng</a>`);
        }
        show(`<div class="summary-list">
                <div class="summary-row"><span class="muted">Mã giao dịch</span><strong>${esc(gd.ma_giao_dich)}</strong></div>
                <div class="summary-row"><span class="muted">Đơn hàng</span><strong>${esc(gd.ma_don)}</strong></div>
                <div class="summary-row"><span class="muted">Hạn thanh toán</span><strong>${esc(fmtHan(gd.han))}</strong></div>
                <div class="summary-row"><span class="muted">Còn lại</span><strong id="gwCountdown"></strong></div>
                <div class="summary-row total"><span>Số tiền</span><span>${money(gd.so_tien)}</span></div>
            </div>
            <div class="mt-16 row row-wrap">
                <button class="btn btn-primary" type="button" data-action="vnpay">Thanh toán qua VNPay</button>
                <button class="btn btn-outline" type="button" data-action="huy">Hủy thanh toán</button>
            </div>
            <div class="notice notice-warning mt-16" id="gwCancelConfirm" hidden>
                <p>Hủy thanh toán sẽ hủy đơn ${esc(gd.ma_don)}. Bạn có thể mua lại sau ở Đơn hàng của tôi.</p>
                <div class="row row-wrap mt-8">
                    <button class="btn btn-danger btn-sm" type="button" id="gwCancelYes">Hủy đơn</button>
                    <button class="btn btn-ghost btn-sm" type="button" id="gwCancelNo">Không hủy</button>
                </div>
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
        root.innerHTML = `<section class="card"><div class="card-header"><h3>Thông tin thanh toán</h3></div>
            <div class="card-body">${body}</div></section>`;
    }

    root.addEventListener('click', async (e) => {
        if (e.target.closest('#gwCancelNo')) { $('#gwCancelConfirm').hidden = true; return; }
        const yes = e.target.closest('#gwCancelYes');
        if (yes) {
            yes.disabled = true;
            try {
                await postJson(`/api/don-hang/${donHangId}/huy`, { ly_do: 'Khách hủy thanh toán' });
                location.href = `/don-hang-cua-toi/${donHangId}`;
            } catch (err) {
                toast(err.message, 'error');
                yes.disabled = false;
            }
            return;
        }
        const button = e.target.closest('[data-action]');
        if (!button) return;
        if (button.dataset.action === 'huy') { $('#gwCancelConfirm').hidden = false; return; }
        buttons().forEach((b) => { b.disabled = true; });
        try {
            location.href = (await postJson(`/api/thanh-toan/vnpay/${encodeURIComponent(ma)}`)).url;
        } catch (err) {
            toast(err.message, 'error');
            buttons().forEach((b) => { b.disabled = false; });
        }
    });

    load();
})();
