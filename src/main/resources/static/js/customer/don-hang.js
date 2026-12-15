'use strict';
/*
 * Các màn đơn hàng của khách, chạy theo <body data-page>:
 *  ord-placed    /dat-hang/thanh-cong?id=   GET /api/don-hang/{id}
 *  ord-my-orders /don-hang-cua-toi           GET /api/don-hang
 *  ord-detail    /don-hang-cua-toi/{id}      GET /api/don-hang/{id}, POST /api/don-hang/{id}/huy, POST /api/don-hang/{id}/xac-nhan-da-nhan
<<<<<<< HEAD
 *  Đơn online còn hạn (danh sách và chi tiết): câu "Vui lòng thanh toán lại trước HH:mm ngày dd/MM/yyyy" và nút "Thanh toán lại",
 *    không hiện đồng hồ đếm ngược; khách bấm nút mới sang trang thanh toán. Một setInterval ngầm theo han_thanh_toan (ISO):
 *    qua hạn thì bỏ nút và tải lại dữ liệu: server đã hủy đơn quá hạn khi đọc (DonHangService.huyDonQuaHanCua) nên đơn hiện "Đã hủy".
 *    Bấm -> POST /api/thanh-toan/tao-link {don_hang_id} -> {url} trang thanh toán VNPay. Server vẫn kiểm hạn khi tạo link.
 *  Mua lại (đơn đã hủy, bị từ chối, giao thất bại, đã giao, hoàn tất): POST /api/don-hang/{id}/mua-lai
 *    -> {so_dong_da_them, bo_qua: [câu báo]} -> GET /api/gio-hang: giỏ đặt được thì mở thẳng /thanh-toan,
 *    còn dòng hết hàng, ngừng bán, vượt tồn hay cần hỏi gộp giỏ thì mở /gio-hang để khách sửa trước.
 *    Câu báo món bỏ qua nằm ở sessionStorage ff_mua_lai_bao, trang mở ra (thanh toán hoặc giỏ) hiện rồi xóa.
 *  Ô lọc trạng thái chỉ có các trạng thái khách đang có đơn, kèm số đơn.
 * Phần vẽ dùng chung nằm ở shared/don-hang-ui.js. Kiểu dáng: khối "Trang đơn hàng của khách" (.ord-page) trong main.css.
 * LUỒNG: JS -> DonHangController -> DonHangService -> DonHangRepository. Số liệu luôn đọc từ DB, không lưu ở trình duyệt.
=======
 *  Đơn online còn hạn (danh sách và chi tiết): nút "Tiếp tục thanh toán" đếm ngược tới han_thanh_toan (ISO, setInterval),
 *    về 0 thì ẩn nút; bấm -> POST /api/thanh-toan/tao-link {don_hang_id} -> {url} cổng FreshFruit Pay (mô phỏng).
 *    Server vẫn kiểm hạn khi tạo link.
 * Phần vẽ dùng chung nằm ở shared/don-hang-ui.js.
 * LUỒNG: JS -> OrderController -> OrderService -> OrderRepository. Số liệu luôn đọc từ DB, không lưu ở trình duyệt.
>>>>>>> origin/develop
 */
(() => {
    const { when, summary, delivery, timeline } = DH;
    const MUA_LAI = ['cancelled', 'rejected', 'delivery_failed', 'delivered', 'completed'];
    const canCancel = (o) => o.trang_thai === 'pending_payment' || o.trang_thai === 'pending_confirm';
    const canBuyAgain = (o) => MUA_LAI.includes(o.trang_thai);
    const get = (url) => fetch(url).then((r) => (r.ok ? r.json() : Promise.reject(new Error('Không tìm thấy đơn hàng.'))));
    const idParam = () => new URLSearchParams(location.search).get('id');
    const PAY_METHOD = { cod: 'COD', online: 'VNPay' };
    const label = (s) => (STATUS[s] || {}).label || s;

    // Nút thanh toán: chỉ đơn chờ thanh toán còn hạn, không đếm ngược. Một setInterval ngầm kiểm hạn mọi nút; qua hạn thì gọi onExpire (vẽ lại từ server).
    let onExpire = () => {};
    const conHan = (o) => o.trang_thai === 'pending_payment' && o.han_thanh_toan && new Date(o.han_thanh_toan) > Date.now();
    const payButton = (o, size = 'btn-sm', text = 'Thanh toán lại') => (conHan(o)
        ? `<button class="btn btn-primary ${size}" type="button" data-pay="${o.id}" data-han="${esc(o.han_thanh_toan)}">${text}</button>` : '');
    // Hạn thanh toán theo giờ Việt Nam: "23:21 ngày 15/12/2026".
    const hanVn = (iso) => {
        const p = Object.fromEntries(new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit',
            day: '2-digit', month: '2-digit', year: 'numeric', hourCycle: 'h23' }).formatToParts(new Date(iso)).map((x) => [x.type, x.value]));
        return `${p.hour}:${p.minute} ngày ${p.day}/${p.month}/${p.year}`;
    };
    const payNote = (o) => (conHan(o) ? `Vui lòng thanh toán lại trước ${hanVn(o.han_thanh_toan)}.` : '');
    const tick = () => {
        let expired = false;
        document.querySelectorAll('[data-han]').forEach((b) => {
            if (new Date(b.dataset.han) - Date.now() <= 0) { b.remove(); expired = true; }
        });
        if (expired) setTimeout(() => onExpire(), 1500); // chờ một nhịp để giờ server cũng đã qua hạn
    };
    setInterval(tick, 1000);

    const buyAgainButton = (o, cls = 'btn-outline btn-sm') => (canBuyAgain(o) ? `<button class="btn ${cls}" type="button" data-buy-again="${o.id}">Mua lại</button>` : '');

    // Giỏ đặt được ngay: có dòng, không cần hỏi gộp giỏ tạm, mọi dòng còn bán và đủ tồn (cùng điều kiện nút Thanh toán ở gio-hang.js).
    // Đọc giỏ lỗi thì coi như chưa đặt được, để khách xem giỏ.
    async function cartReady() {
        try {
            const gio = await (await fetch('/api/gio-hang')).json();
            return !gio.can_hoi_gop && gio.dong.length > 0 && gio.dong.every((l) => l.con_ban && l.so_luong <= l.ton_kha_dung);
        } catch {
            return false;
        }
    }

    document.addEventListener('click', async (e) => {
        const pay = e.target.closest('[data-pay]');
        const again = e.target.closest('[data-buy-again]');
        if (pay) {
            pay.disabled = true;
            try { location.href = (await postJson('/api/thanh-toan/tao-link', { don_hang_id: Number(pay.dataset.pay) })).url; } catch (err) { toast(err.message, 'error'); onExpire(); }
        } else if (again) {
            again.disabled = true;
            try {
                const r = await postJson(`/api/don-hang/${again.dataset.buyAgain}/mua-lai`);
                if (!r.so_dong_da_them) {
                    toast(r.bo_qua.length ? r.bo_qua.join(' ') : 'Không thêm được sản phẩm nào vào giỏ.', 'error');
                    again.disabled = false;
                    return;
                }
                // Câu báo món bị bỏ qua được trang mở ra hiện sau khi chuyển trang.
                if (r.bo_qua.length) sessionStorage.setItem('ff_mua_lai_bao', r.bo_qua.join(' '));
                window.dispatchEvent(new Event('cart:changed'));
                location.href = (await cartReady()) ? '/thanh-toan' : '/gio-hang';
            } catch (err) {
                toast(err.message, 'error');
                again.disabled = false;
            }
        }
    });

    // Bảng món của khách: dòng combo liệt kê món bên trong; dòng không có SKU thì không vẽ ô SKU trống.
    const itemsOf = (o) => `<div class="ord-items">${o.dong.map((i) => `<div class="ord-item-row">
            <div><strong>${esc(i.ten)}</strong>${i.sku ? `<span class="small muted"> · ${esc(i.sku)}</span>` : ''}
            ${i.thanh_phan ? `<div class="small muted">${i.thanh_phan.map((t) => `${esc(t.ten)} × ${t.so_luong}`).join(', ')}</div>` : ''}</div>
            <span class="small muted">${money(i.don_gia)} × ${i.so_luong}</span>
            <strong>${money(i.thanh_tien)}</strong></div>`).join('')}</div>`;

    const reasonOf = (o) => (o.ly_do && ['cancelled', 'rejected', 'delivery_failed'].includes(o.trang_thai) ? o.ly_do : '');

    const pages = {
        // Màn đặt thành công: tóm tắt đơn vừa tạo và bước tiếp theo.
        async 'ord-placed'() {
            const root = $('#placedRoot');
<<<<<<< HEAD
            const draw = async () => {
                try {
                    const o = await get(`/api/don-hang/${idParam()}`);
                    root.innerHTML = `<div class="ord-result">
                        <div class="ord-result-head"><h1>Đặt hàng thành công</h1>
                        <p>Mã đơn <strong>${esc(o.ma)}</strong> ${statusBadge(o.trang_thai)}</p>
                        <p class="muted small">${o.phuong_thuc === 'cod' ? 'Cửa hàng sẽ xác nhận đơn sớm. Bạn trả tiền khi nhận hàng.' : 'Đơn đang chờ thanh toán VNPay.'}</p>
                        <div class="ord-actions">${payButton(o, '', 'Thanh toán')}<a class="btn btn-outline" href="/don-hang-cua-toi/${o.id}">Xem đơn hàng</a>
                        </div></div>
                        <div class="ord-layout">
                            <section class="ord-card"><div class="ord-card-head"><h2>Sản phẩm</h2></div>${itemsOf(o)}</section>
                            <aside class="ord-card"><div class="ord-card-head"><h2>Giao tới</h2></div><div class="ord-card-body">${delivery(o)}${summary(o)}</div></aside>
                        </div></div>`;
                    tick();
                } catch (err) {
                    root.innerHTML = `<div class="ord-card ord-empty"><p>${esc(err.message)}</p><a class="btn btn-outline btn-sm" href="/don-hang-cua-toi">Về đơn hàng của tôi</a></div>`;
                }
            };
            onExpire = draw;
            draw();
=======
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
>>>>>>> origin/develop
        },

        // Danh sách đơn của khách, lọc theo mã và trạng thái ở trình duyệt.
        // gomDonGuest=true: server trả thêm đơn giao tới SĐT của khách dù thuộc người khác (cờ don_guest).
        async 'ord-my-orders'() {
            const empty = $('#myOrdersEmpty');
            let orders = [];
            let current = '';
            const load = async () => {
                try {
                    orders = await get('/api/don-hang?gomDonGuest=true');
                } catch {
                    $('#myOrdersEmptyText').textContent = 'Không tải được danh sách đơn hàng. Vui lòng tải lại trang.';
                    empty.hidden = false;
                    return;
                }
                drawChips();
                draw();
            };
            // Chip trạng thái: chỉ trạng thái đang có đơn, theo thứ tự của STATUS; trạng thái đang chọn mà hết đơn thì về Tất cả.
            const drawChips = () => {
                const count = {};
                orders.forEach((o) => { count[o.trang_thai] = (count[o.trang_thai] || 0) + 1; });
                const keys = [...Object.keys(STATUS).filter((k) => count[k]), ...Object.keys(count).filter((k) => !STATUS[k])];
                if (current && !count[current]) current = '';
                $('#orderStatusChips').innerHTML = [['', 'Tất cả', orders.length], ...keys.map((k) => [k, label(k), count[k]])]
                    .map(([k, text, n]) => `<button type="button" class="ord-chip${k === current ? ' active' : ''}" data-status="${esc(k)}" aria-pressed="${k === current}">${esc(text)}<span>${n}</span></button>`).join('');
            };
            const draw = () => {
                const q = $('#orderSearch').value;
                const rows = orders.filter((o) => (!current || o.trang_thai === current) && khopTuKhoa(o.ma, q));
                $('#myOrdersEmptyText').textContent = orders.length ? 'Không có đơn hàng phù hợp.' : 'Bạn chưa có đơn hàng nào.';
                empty.hidden = rows.length > 0;
                $('#myOrdersList').innerHTML = rows.map((o) => `<article class="ord-order">
                    <div class="ord-order-head">
                        <div><a class="ord-order-code" ${o.don_guest ? '' : `href="/don-hang-cua-toi/${o.id}"`}>${esc(o.ma)}</a>
                        <span class="small muted">${when(o.ngay_dat)}${o.phuong_thuc ? ' · ' + esc(PAY_METHOD[o.phuong_thuc] || o.phuong_thuc) : ''}</span></div>
                        ${statusBadge(o.trang_thai)}
                    </div>
                    ${o.don_guest ? '<p class="small muted"><span class="ord-tag">Đơn khách vãng lai</span> đặt cùng số điện thoại của bạn</p>' : ''}
                    ${o.mon ? `<p class="ord-order-items" title="${esc(o.mon)}">${esc(o.mon)}</p>` : ''}
                    ${reasonOf(o) ? `<p class="ord-order-reason">${esc(reasonOf(o))}</p>` : ''}
                    ${!o.don_guest && payNote(o) ? `<p class="ord-order-pay">${payNote(o)}</p>` : ''}
                    <div class="ord-order-foot"><span class="small muted">Tổng tiền <strong class="ord-money">${money(o.tong_tien)}</strong></span>
                    ${o.don_guest ? '' : `<div class="ord-actions">${payButton(o)}${buyAgainButton(o)}<a class="btn btn-ghost btn-sm" href="/don-hang-cua-toi/${o.id}">Chi tiết</a></div>`}</div>
                </article>`).join('');
                tick();
            };
            $('#orderSearch').addEventListener('input', draw);
            $('#orderStatusChips').addEventListener('click', (e) => {
                const chip = e.target.closest('[data-status]');
                if (!chip) return;
                current = chip.dataset.status;
                drawChips();
                draw();
            });
            onExpire = load;
            load();
        },

        // Chi tiết đơn: hủy khi chưa duyệt, xác nhận đã nhận khi đã giao, mua lại khi đơn đã kết thúc.
        async 'ord-detail'() {
            const id = document.body.dataset.orderId;
            const root = $('#detailRoot');
            const draw = async () => {
                try {
                    const o = await get(`/api/don-hang/${id}`);
                    $('#detailTitle').textContent = `Đơn ${o.ma}`;
<<<<<<< HEAD
                    $('#detailSub').innerHTML = `${statusBadge(o.trang_thai)}<span class="small muted">Đặt lúc ${when(o.ngay_dat)}</span>`;
                    $('#detailActions').innerHTML = `${payButton(o, '')}${buyAgainButton(o, 'btn-primary')}
                        ${o.trang_thai === 'delivered' ? '<button class="btn btn-primary" type="button" id="receiveOrder">Đã nhận hàng</button>' : ''}
                        ${canCancel(o) ? '<button class="btn btn-outline ord-btn-danger" type="button" id="cancelOrder">Hủy đơn</button>' : ''}`;
                    root.innerHTML = `${reasonOf(o) ? `<div class="ord-alert ord-alert-danger">${esc(reasonOf(o))}</div>` : ''}
                        ${payNote(o) ? `<div class="ord-alert ord-alert-warning">${payNote(o)}</div>` : ''}
                        <div class="ord-layout">
                            <div class="ord-stack">
                                <section class="ord-card"><div class="ord-card-head"><h2>Sản phẩm</h2><span class="small muted">${o.dong.length} món</span></div>${itemsOf(o)}
                                    <div class="ord-card-body ord-card-foot">${summary(o)}</div></section>
                                <section class="ord-card"><div class="ord-card-head"><h2>Tiến trình</h2></div><div class="ord-card-body">${timeline(o)}</div></section>
                            </div>
                            <aside class="ord-card ord-summary"><div class="ord-card-head"><h2>Giao hàng và thanh toán</h2></div><div class="ord-card-body">${delivery(o)}</div></aside>
                        </div>`;
=======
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
>>>>>>> origin/develop
                    $('#cancelOrder')?.addEventListener('click', () => openModal('cancelModal'));
                    tick();
                    $('#receiveOrder')?.addEventListener('click', async () => {
                        try { await postJson(`/api/don-hang/${id}/xac-nhan-da-nhan`); } catch (err) { toast(err.message, 'error'); }
                        draw();
                    });
                } catch (err) {
                    $('#detailActions').innerHTML = '';
                    root.innerHTML = `<div class="ord-card ord-empty"><p>${esc(err.message)}</p><a class="btn btn-outline btn-sm" href="/don-hang-cua-toi">Về danh sách đơn</a></div>`;
                }
            };
            onExpire = draw;
            $('#cancelReason').innerHTML = ['Đổi ý, không muốn mua nữa', 'Đặt nhầm sản phẩm', 'Muốn đổi địa chỉ giao hàng', 'Lý do khác']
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
