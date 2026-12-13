'use strict';
/*
 * Kết quả thanh toán (templates/customer/payment/ket-qua-thanh-toan.html). Chỉ đọc, không ghi DB.
 * LUỒNG:
 *   tải trang      -> GET /api/thanh-toan/ket-qua?ma=  nhận {trang_thai_gd, ngoai_le, so_tien, don_hang_id, ma_don,
 *                     trang_thai_don, thanh_toan, han, co_the_tra_lai}
 *   thanh toán lại -> POST /api/thanh-toan/tao-link {don_hang_id}, nhận {url} rồi chuyển sang cổng giả lập.
 */
(() => {
    const root = $('#resultRoot');
    const ma = new URLSearchParams(location.search).get('ma');
    const fmtHan = (s) => (s ? `${s.slice(11, 16)} ngày ${s.slice(8, 10)}/${s.slice(5, 7)}/${s.slice(0, 4)}` : '');

    // Một trạng thái -> [tiêu đề, loại notice, câu báo].
    function state(r) {
        if (r.trang_thai_gd === 'success' && r.ngoai_le === 'paid_after_cancel') {
            return ['Đơn đã bị hủy', 'danger', `Cửa hàng đã nhận ${money(r.so_tien)} nhưng đơn ${esc(r.ma_don)} đã hủy. Cửa hàng sẽ liên hệ để hoàn tiền.`];
        }
        if (r.trang_thai_gd === 'success' && r.ngoai_le === 'late_payment') {
            return ['Thanh toán sau hạn', 'warning', `Cửa hàng đã nhận ${money(r.so_tien)} sau hạn thanh toán của đơn ${esc(r.ma_don)}. Cửa hàng sẽ liên hệ để xử lý.`];
        }
        if (r.trang_thai_gd === 'success') {
            return ['Thanh toán thành công', 'info', `Cửa hàng đã nhận ${money(r.so_tien)} cho đơn ${esc(r.ma_don)}. Đơn đang chờ cửa hàng xác nhận.`];
        }
        if (r.co_the_tra_lai) {
            return ['Chưa nhận được thanh toán', 'warning', `Giao dịch chưa hoàn tất. Đơn vẫn được giữ tới ${esc(fmtHan(r.han))}, bạn có thể thanh toán lại.`];
        }
        return ['Đơn không còn chờ thanh toán', 'danger', `Đơn ${esc(r.ma_don)} đã hết hạn thanh toán hoặc đã hủy.`];
    }

    async function load() {
        if (!ma) return show('Không tìm thấy giao dịch', '<div class="notice notice-danger">Thiếu mã giao dịch.</div>');
        const res = await fetch(`/api/thanh-toan/ket-qua?ma=${encodeURIComponent(ma)}`);
        const r = await res.json().catch(() => null);
        if (!res.ok) return show('Không tìm thấy giao dịch', `<div class="notice notice-danger">${esc(r?.message || 'Không tải được kết quả.')}</div>`);
        const [title, kind, message] = state(r);
        const payAgain = r.co_the_tra_lai && r.trang_thai_gd !== 'success'
            ? `<button class="btn btn-primary" type="button" id="payAgain" data-id="${Number(r.don_hang_id)}">Thanh toán lại</button>` : '';
        show(title, `<div class="notice notice-${kind}">${message}</div>
            <div class="summary-list">
                <div class="summary-row"><span class="muted">Mã đơn</span><strong>${esc(r.ma_don)}</strong></div>
                <div class="summary-row"><span class="muted">Mã giao dịch</span><strong>${esc(r.ma_giao_dich)}</strong></div>
                <div class="summary-row"><span class="muted">Số tiền</span><strong>${money(r.so_tien)}</strong></div>
            </div>
            <p class="small muted mt-16">Trang này chỉ hiển thị trạng thái. Kết quả chính thức do cổng thanh toán báo về cửa hàng.</p>
            <div class="mt-16 row row-wrap">
                ${payAgain}
                <a href="/don-hang-cua-toi/${Number(r.don_hang_id)}" class="btn btn-outline">Xem chi tiết đơn</a>
                <a href="/san-pham" class="btn btn-ghost">Tiếp tục mua sắm</a>
            </div>`);
    }

    function show(title, body) {
        root.innerHTML = `<section class="card"><div class="card-header"><h3>${title}</h3></div><div class="card-body">${body}</div></section>`;
    }

    root.addEventListener('click', async (e) => {
        const button = e.target.closest('#payAgain');
        if (!button) return;
        button.disabled = true;
        try {
            const link = await postJson('/api/thanh-toan/tao-link', { don_hang_id: Number(button.dataset.id) });
            location.href = link.url;
        } catch (err) {
            toast(err.message, 'error');
            button.disabled = false;
        }
    });

    load();
})();
