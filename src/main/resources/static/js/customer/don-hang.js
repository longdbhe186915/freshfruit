'use strict';
/*
 * Các màn đơn hàng của khách, chạy theo <body data-page>:
 *  ord-placed    /dat-hang/thanh-cong?id=   GET /api/don-hang/{id}
 *  ord-my-orders /don-hang-cua-toi           GET /api/don-hang
 *  ord-detail    /don-hang-cua-toi/{id}      GET /api/don-hang/{id}, POST /api/don-hang/{id}/huy, POST /api/don-hang/{id}/xac-nhan-da-nhan,
 *                                            đơn online chờ trả: POST /api/thanh-toan/tao-link {don_hang_id} -> {url} cổng giả lập
 * Phần vẽ dùng chung nằm ở shared/don-hang-ui.js.
 * LUỒNG: JS -> DonHangController -> DonHangService -> DonHangRepository. Số liệu luôn đọc từ DB, không lưu ở trình duyệt.
 */
(() => {
    const { when, payBadge, summary, itemsTable, delivery, timeline } = DH;
    const canCancel = (o) => o.trang_thai === 'pending_payment' || o.trang_thai === 'pending_confirm';
    const get = (url) => fetch(url).then((r) => (r.ok ? r.json() : Promise.reject(new Error('Không tìm thấy đơn hàng.'))));
    const idParam = () => new URLSearchParams(location.search).get('id');

    const pages = {
        // Màn đặt thành công: tóm tắt đơn vừa tạo và bước tiếp theo.
        async 'ord-placed'() {
            const root = $('#placedRoot');
            try {
                const o = await get(`/api/don-hang/${idParam()}`);
                root.innerHTML = `<div class="card"><div class="card-body">
                    <p>Mã đơn <strong>${esc(o.ma)}</strong> ${statusBadge(o.trang_thai)}</p>
                    ${o.phuong_thuc === 'cod' ? '<p class="muted">Cửa hàng sẽ xác nhận đơn sớm. Bạn trả tiền khi nhận hàng.</p>' : '<p class="muted">Đơn chờ thanh toán online.</p>'}
                    ${delivery(o)}${itemsTable(o)}${summary(o)}
                    <div class="row mt-16"><a class="btn btn-primary" href="/don-hang-cua-toi/${o.id}">Xem đơn hàng</a>
                    <a class="btn btn-outline" href="/san-pham">Tiếp tục mua sắm</a></div></div></div>`;
            } catch (err) {
                root.innerHTML = `<div class="card empty-state">${esc(err.message)}</div>`;
            }
        },

        // Danh sách đơn của khách, lọc theo mã và trạng thái ở trình duyệt.
        // gomDonGuest=true: server trả thêm đơn giao tới SĐT của khách dù thuộc người khác (cờ don_guest).
        async 'ord-my-orders'() {
            const orders = await get('/api/don-hang?gomDonGuest=true');
            const status = $('#orderStatusFilter');
            status.innerHTML = '<option value="">Tất cả trạng thái</option>' + Object.entries(STATUS).map(([k, v]) => `<option value="${k}">${esc(v.label)}</option>`).join('');
            const draw = () => {
                const q = $('#orderSearch').value.trim().toLowerCase();
                const rows = orders.filter((o) => (!status.value || o.trang_thai === status.value) && o.ma.toLowerCase().includes(q));
                $('#myOrdersEmpty').hidden = rows.length > 0;
                $('#myOrdersList').innerHTML = rows.map((o) => `<article class="card"><div class="card-body">
                    <div class="row row-between"><strong>${esc(o.ma)}</strong>${statusBadge(o.trang_thai)}</div>
                    ${o.don_guest ? '<p class="small"><span class="badge badge-info">Đơn khách vãng lai</span> đặt cùng số điện thoại của bạn</p>' : ''}
                    <p class="small muted">Đặt ${when(o.ngay_dat)} · Giao ${fmtDate(o.ngay_giao)}</p>
                    <div class="row row-between"><strong>${money(o.tong_tien)}</strong>
                    ${o.don_guest ? '' : `<a class="btn btn-outline btn-sm" href="/don-hang-cua-toi/${o.id}">Chi tiết</a>`}</div></div></article>`).join('');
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
                        <section class="card"><div class="card-header"><h3>Sản phẩm</h3></div>${itemsTable(o)}<div class="card-body">${summary(o)}</div></section>
                        <section class="card"><div class="card-header"><h3>Tiến trình</h3></div><div class="card-body">${timeline(o)}</div></section>
                        <div class="row">${o.phuong_thuc === 'online' && o.trang_thai === 'pending_payment' ? '<button class="btn btn-primary" type="button" id="payOrder">Thanh toán</button>' : ''}
                        ${canCancel(o) ? '<button class="btn btn-danger" type="button" id="cancelOrder">Hủy đơn</button>' : ''}
                        ${o.trang_thai === 'delivered' ? '<button class="btn btn-primary" type="button" id="receiveOrder">Đã nhận hàng</button>' : ''}</div></div>`;
                    $('#cancelOrder')?.addEventListener('click', () => openModal('cancelModal'));
                    // Server kiểm hạn; quá hạn thì báo lỗi, không tạo link.
                    $('#payOrder')?.addEventListener('click', async (e) => {
                        e.target.disabled = true;
                        try { location.href = (await postJson('/api/thanh-toan/tao-link', { don_hang_id: Number(id) })).url; } catch (err) { toast(err.message, 'error'); e.target.disabled = false; }
                    });
                    $('#receiveOrder')?.addEventListener('click', async () => {
                        try { await postJson(`/api/don-hang/${id}/xac-nhan-da-nhan`); } catch (err) { toast(err.message, 'error'); }
                        draw();
                    });
                } catch (err) {
                    root.innerHTML = `<div class="card empty-state">${esc(err.message)}</div>`;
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
