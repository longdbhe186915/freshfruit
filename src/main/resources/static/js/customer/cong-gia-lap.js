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
 *   Đổi phương thức -> /thanh-toan?don={don_hang_id}: chọn lại VNPay hoặc COD cho chính đơn này (customer/thanh-toan.js).
 *   Giao dịch đã có kết quả hoặc đơn không còn chờ thanh toán (đã trả, đã hủy, đã đổi sang COD): chuyển thẳng sang trang
 *                    kết quả hoặc chi tiết đơn bằng location.replace, nên bấm Back không quay lại được trang trả tiền.
 */
(() => {
    const root = $('#gatewayRoot');
    const ma = new URLSearchParams(location.search).get('ma');
    const ketQuaUrl = () => `/thanh-toan/ket-qua?ma=${encodeURIComponent(ma)}`;
    const buttons = () => root.querySelectorAll('[data-action]');
    let donHangId = null;

    async function load() {
        if (!ma) return show('<div class="notice notice-danger">Thiếu mã giao dịch.</div>');
        const res = await fetch(`/api/thanh-toan/ket-qua?ma=${encodeURIComponent(ma)}`);
        const gd = await res.json().catch(() => null);
        if (!res.ok) return show(`<div class="notice notice-danger">${esc(gd?.message || 'Không tải được giao dịch.')}</div>`);
        if (gd.trang_thai_gd !== 'created' && gd.trang_thai_gd !== 'expired') return location.replace(ketQuaUrl());
        donHangId = Number(gd.don_hang_id);
        if (gd.trang_thai_don && gd.trang_thai_don !== 'pending_payment') return location.replace(`/don-hang-cua-toi/${donHangId}`);
        show(`<div class="summary-list">
                <div class="summary-row"><span class="muted">Mã giao dịch</span><strong>${esc(gd.ma_giao_dich)}</strong></div>
                <div class="summary-row"><span class="muted">Đơn hàng</span><strong>${esc(gd.ma_don)}</strong></div>
                <div class="summary-row"><span class="muted">Hạn thanh toán</span><strong>${esc(DH.hanVn(gd.han_thanh_toan))}</strong></div>
                <div class="summary-row"><span class="muted">Còn lại</span><strong id="gwCountdown"></strong></div>
                <div class="summary-row total"><span>Số tiền</span><span>${money(gd.so_tien)}</span></div>
            </div>
            <div class="mt-16 row row-wrap">
                <button class="btn btn-primary" type="button" data-action="vnpay">Thanh toán qua VNPay</button>
                <button class="btn btn-outline" type="button" data-action="doi">Đổi phương thức thanh toán</button>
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
        if (button.dataset.action === 'doi') { location.href = `/thanh-toan?don=${donHangId}`; return; }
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
