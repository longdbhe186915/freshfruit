'use strict';
/*
 * Các màn đơn hàng của khách, chạy theo <body data-page>:
 *  ord-placed    /dat-hang/thanh-cong?id=   GET /api/don-hang/{id}
 *  ord-my-orders /don-hang-cua-toi           GET /api/don-hang
 *  ord-detail    /don-hang-cua-toi/{id}      GET /api/don-hang/{id}, POST /api/don-hang/{id}/huy, POST /api/don-hang/{id}/xac-nhan-da-nhan
 *  Đơn online còn hạn (danh sách và chi tiết): nút "Tiếp tục thanh toán" đếm ngược tới han_thanh_toan (ISO, setInterval),
 *    về 0 thì ẩn nút; bấm -> POST /api/thanh-toan/tao-link {don_hang_id} -> {url} cổng FreshFruit Pay (mô phỏng).
 *    Server vẫn kiểm hạn khi tạo link.
 * Phần vẽ dùng chung nằm ở shared/don-hang-ui.js.
 * LUỒNG: JS -> OrderController -> OrderService -> OrderRepository. Số liệu luôn đọc từ DB, không lưu ở trình duyệt.
 */
(() => {
    const { when, summary, delivery, timeline } = DH;
    const canCancel = (o) => o.trang_thai === 'pending_payment' || o.trang_thai === 'pending_confirm';
    const get = (url) => fetch(url).then((r) => (r.ok ? r.json() : Promise.reject(new Error('Không tìm thấy đơn hàng.'))));
    const idParam = () => new URLSearchParams(location.search).get('id');
    const PAY_METHOD = { cod: 'Trả khi nhận hàng (COD)', online: 'FreshFruit Pay (mô phỏng)' };

    // Nút "Tiếp tục thanh toán": chỉ đơn chờ thanh toán còn hạn. Một setInterval cập nhật mọi nút trên trang.
    const conHan = (o) => o.trang_thai === 'pending_payment' && o.han_thanh_toan && new Date(o.han_thanh_toan) > Date.now();
    const payButton = (o) => (conHan(o) ? `<button class="btn btn-primary btn-sm" type="button" data-pay="${o.id}" data-han="${esc(o.han_thanh_toan)}">
        Tiếp tục thanh toán · còn <span data-countdown></span></button>` : '');
    const tick = () => document.querySelectorAll('[data-han]').forEach((b) => {
        const left = new Date(b.dataset.han) - Date.now();
        if (left <= 0) { b.remove(); return; }
        const s = Math.floor(left / 1000);
        b.querySelector('[data-countdown]').textContent = `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
    });
    setInterval(tick, 1000);
    document.addEventListener('click', async (e) => {
        const button = e.target.closest('[data-pay]');
        if (!button) return;
        button.disabled = true;
        try { location.href = (await postJson('/api/thanh-toan/tao-link', { don_hang_id: Number(button.dataset.pay) })).url; } catch (err) { toast(err.message, 'error'); button.disabled = false; }
    });

    // Bảng món của khách: dòng combo liệt kê món bên trong; dòng không có SKU thì không vẽ ô SKU trống.
    const itemsOf = (o) => `<div class="table-wrap"><table class="data-table">
        <thead><tr><th>Sản phẩm</th><th>Đơn giá</th><th>Số lượng</th><th>Thành tiền</th></tr></thead>
        <tbody>${o.dong.map((i) => `<tr><td><strong>${esc(i.ten)}</strong>${i.sku ? `<div class="small muted">${esc(i.sku)}</div>` : ''}
            ${i.thanh_phan ? `<ul class="small muted">${i.thanh_phan.map((t) => `<li>${esc(t.ten)} (${esc(t.sku)}) × ${t.so_luong}</li>`).join('')}</ul>` : ''}</td>
            <td>${money(i.don_gia)}</td><td>${i.so_luong}</td><td><strong>${money(i.thanh_tien)}</strong></td></tr>`).join('')}</tbody></table></div>`;

    const pages = {
        // Màn đặt thành công: tóm tắt đơn vừa tạo và bước tiếp theo.
        async 'ord-placed'() {
            const root = $('#placedRoot');
            try {
                const o = await get(`/api/don-hang/${idParam()}`);
                root.innerHTML = `<div class="card"><div class="card-body">
                    <p>Mã đơn <strong>${esc(o.ma)}</strong> ${statusBadge(o.trang_thai)}</p>
                    <p class="muted">${esc(DH.nextStep(o))}</p>
                    ${delivery(o)}${itemsOf(o)}${summary(o)}
                    <div class="row mt-16"><a class="btn btn-primary" href="/don-hang-cua-toi/${o.id}">Xem đơn hàng</a>
                    <a class="btn btn-outline" href="/san-pham">Tiếp tục mua sắm</a></div></div></div>`;
            } catch (err) {
                root.innerHTML = `<div class="card empty-state"><p>${esc(err.message)}</p><div class="mt-16"><a class="btn btn-outline" href="/don-hang-cua-toi">Về đơn hàng của tôi</a></div></div>`;
            }
        },

        // Danh sách đơn của khách, lọc theo mã và trạng thái ở trình duyệt.
        // gomDonGuest=true: server trả thêm đơn giao tới SĐT của khách dù thuộc người khác (cờ don_guest).
        // Ô lọc lấy nhãn từ STATUS (demo/cua-hang.js), đổ trước khi tải để API lỗi vẫn có ô lọc; lỗi tải thì báo trong ô trống.
        async 'ord-my-orders'() {
            const status = $('#orderStatusFilter');
            status.innerHTML = '<option value="">Tất cả trạng thái</option>' + Object.entries(STATUS).map(([k, v]) => `<option value="${k}">${esc(v.label)}</option>`).join('');
            const empty = $('#myOrdersEmpty');
            let orders;
            try {
                orders = await get('/api/don-hang?gomDonGuest=true');
            } catch {
                $('#myOrdersEmptyText').textContent = 'Không tải được danh sách đơn hàng. Vui lòng tải lại trang.';
                empty.hidden = false;
                return;
            }
            const draw = () => {
                const q = $('#orderSearch').value;
                const rows = orders.filter((o) => (!status.value || o.trang_thai === status.value) && khopTuKhoa(o.ma, q));
                $('#myOrdersEmptyText').textContent = orders.length ? 'Không có đơn hàng phù hợp.' : 'Chưa có đơn hàng nào.';
                empty.hidden = rows.length > 0;
                $('#myOrdersList').innerHTML = rows.map((o) => `<article class="card"><div class="card-body">
                    <div class="row row-between"><strong>${esc(o.ma)}</strong>${statusBadge(o.trang_thai)}</div>
                    ${o.don_guest ? '<p class="small"><span class="badge badge-info">Đơn khách vãng lai</span> đặt cùng số điện thoại của bạn</p>' : ''}
                    <p class="small muted">Đặt ${when(o.ngay_dat)} · Giao ${fmtDate(o.ngay_giao)}${o.phuong_thuc ? ' · ' + esc(PAY_METHOD[o.phuong_thuc] || o.phuong_thuc) : ''}</p>
                    <div class="row row-between"><strong>${money(o.tong_tien)}</strong>
                    ${o.don_guest ? '' : `<div class="row">${payButton(o)}<a class="btn btn-outline btn-sm" href="/don-hang-cua-toi/${o.id}">Chi tiết</a></div>`}</div></div></article>`).join('');
                tick();
            };
            $('#orderSearch').addEventListener('input', draw);
            status.addEventListener('change', draw);
            draw();
        },

        // Chi tiết đơn: hủy khi chưa duyệt, xác nhận đã nhận khi đã giao.
        async 'ord-detail'() {
            const id = document.body.dataset.orderId;
            const root = $('#detailRoot');
            const draw = async () => {
                try {
                    const o = await get(`/api/don-hang/${id}`);
                    $('#detailTitle').textContent = `Đơn ${o.ma}`;
                    $('#detailSub').innerHTML = `${statusBadge(o.trang_thai)} · đặt ${when(o.ngay_dat)}`;
                    root.innerHTML = `<div class="stack">
                        ${o.ly_do && ['cancelled', 'rejected'].includes(o.trang_thai) ? `<div class="alert alert-warning">Lý do: ${esc(o.ly_do)}</div>` : ''}
                        <section class="card"><div class="card-header"><h3>Giao hàng</h3></div><div class="card-body">${delivery(o)}</div></section>
                        <section class="card"><div class="card-header"><h3>Sản phẩm</h3></div>${itemsOf(o)}<div class="card-body">${summary(o)}</div></section>
                        <section class="card"><div class="card-header"><h3>Tiến trình</h3></div><div class="card-body">${timeline(o)}</div></section>
                        <div class="row">${payButton(o)}
                        ${canCancel(o) ? '<button class="btn btn-danger" type="button" id="cancelOrder">Hủy đơn</button>' : ''}
                        ${o.trang_thai === 'delivered' ? '<button class="btn btn-primary" type="button" id="receiveOrder">Đã nhận hàng</button>' : ''}
                        ${['delivered','completed'].includes(o.trang_thai) ? `<a class="btn btn-outline" href="/khieu-nai?don_id=${encodeURIComponent(o.id)}">Khiếu nại đơn này</a>` : ''}</div></div>`;
                    $('#cancelOrder')?.addEventListener('click', () => openModal('cancelModal'));
                    tick();
                    $('#receiveOrder')?.addEventListener('click', async () => {
                        try { await postJson(`/api/don-hang/${id}/xac-nhan-da-nhan`); } catch (err) { toast(err.message, 'error'); }
                        draw();
                    });
                } catch (err) {
                    root.innerHTML = `<div class="card empty-state"><p>${esc(err.message)}</p><div class="mt-16"><a class="btn btn-outline" href="/don-hang-cua-toi">Về danh sách đơn</a></div></div>`;
                }
            };
            $('#cancelReason').innerHTML = ['Đổi ý, không muốn mua nữa', 'Đặt nhầm sản phẩm', 'Muốn đổi địa chỉ hoặc thời gian giao', 'Lý do khác']
                .map((r) => `<option>${esc(r)}</option>`).join('');
            $('#cancelForm').addEventListener('submit', async (e) => {
                e.preventDefault();
                const note = $('#cancelNote').value.trim();
                try {
                    await postJson(`/api/don-hang/${id}/huy`, { ly_do: $('#cancelReason').value + (note ? ': ' + note : '') });
                    toast('Đã hủy đơn');
                } catch (err) {
                    toast(err.message, 'error');
                }
                closeModalFrom($('#cancelForm'));
                draw();
            });
            draw();
        }
    };

    pages[document.body.dataset.page]?.();
})();
