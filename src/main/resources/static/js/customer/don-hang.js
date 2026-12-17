'use strict';
/*
 * Các màn đơn hàng của khách, chạy theo <body data-page>:
 *  ord-placed    /dat-hang/thanh-cong?id=   GET /api/don-hang/{id}
 *  ord-my-orders /don-hang-cua-toi           GET /api/don-hang
 *  ord-detail    /don-hang-cua-toi/{id}      GET /api/don-hang/{id}, POST /api/don-hang/{id}/huy, POST /api/don-hang/{id}/xac-nhan-da-nhan
 *  Đơn online còn hạn (danh sách và chi tiết): câu "Vui lòng thanh toán lại trước HH:mm ngày dd/MM/yyyy" và nút "Thanh toán lại",
 *    không hiện đồng hồ đếm ngược; khách bấm nút mới sang trang thanh toán. Một setInterval ngầm theo han_thanh_toan (ISO):
 *    qua hạn thì bỏ nút và tải lại dữ liệu: server đã hủy đơn quá hạn khi đọc (OrderService.huyDonQuaHanCua) nên đơn hiện "Đã hủy".
 *    Bấm -> POST /api/thanh-toan/tao-link {don_hang_id} -> {url} trang thanh toán VNPay. Server vẫn kiểm hạn khi tạo link.
 *  Mua lại (đơn đã hủy, bị từ chối, giao thất bại, đã giao, hoàn tất): POST /api/don-hang/{id}/mua-lai
 *    -> {so_dong_da_them, bo_qua: [câu báo]} -> GET /api/gio-hang: giỏ đặt được thì mở thẳng /thanh-toan,
 *    còn dòng hết hàng, ngừng bán, vượt tồn hay cần hỏi gộp giỏ thì mở /gio-hang để khách sửa trước.
 *    Câu báo món bỏ qua nằm ở sessionStorage ff_mua_lai_bao, trang mở ra (thanh toán hoặc giỏ) hiện rồi xóa.
 *  Ô lọc trạng thái chỉ có các trạng thái khách đang có đơn, kèm số đơn.
 * Phần vẽ dùng chung nằm ở shared/don-hang-ui.js. Kiểu dáng: khối "Trang đơn hàng của khách" (.ord-page) trong main.css.
 * LUỒNG: JS -> OrderController -> OrderService -> OrderRepository. Số liệu luôn đọc từ DB, không lưu ở trình duyệt.
 */
(() => {
    const { when, thoiDiemVn, summary, delivery, timeline } = DH;
    const icon = (name) => `<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><use href="/images/ui/admin-icons.svg#${name}"></use></svg>`;
    const MUA_LAI = ['cancelled', 'rejected', 'delivery_failed', 'delivered', 'completed'];
    const CLAIM_STATES = {
        submitted: ['Chờ tiếp nhận', 'info'],
        reviewing: ['Đang xem xét', 'info'],
        awaiting_customer: ['Chờ khách bổ sung', 'warning'],
        compensating: ['Đang bồi thường', 'info'],
        resolved: ['Đã giải quyết', 'success'],
        rejected: ['Đã từ chối', 'danger'],
        withdrawn: ['Đã rút', '']
    };
    const CLAIM_REASONS = {
        damaged: 'Hàng hỏng',
        spoiled: 'Hàng thối',
        wrong_item: 'Sai sản phẩm',
        missing: 'Thiếu hàng',
        other: 'Lý do khác'
    };
    const CLAIM_OPEN = ['submitted', 'reviewing', 'awaiting_customer', 'compensating'];
    const canCancel = (o) => o.trang_thai === 'pending_payment' || o.trang_thai === 'pending_confirm';
    const canBuyAgain = (o) => MUA_LAI.includes(o.trang_thai);
    const get = async (url) => {
        const r = await fetch(url);
        if (r.ok) return r.json();
        if (r.status === 404) throw new Error('Kh\u00f4ng t\u00ecm th\u1ea5y \u0111\u01a1n h\u00e0ng.');
        throw new Error('Kh\u00f4ng t\u1ea3i \u0111\u01b0\u1ee3c d\u1eef li\u1ec7u \u0111\u01a1n h\u00e0ng. Vui l\u00f2ng th\u1eed l\u1ea1i.');
    };
    const idParam = () => new URLSearchParams(location.search).get('id');
    const PAY_METHOD = { cod: 'COD', online: 'VNPay' };
    const PAY_METHOD_NOTE = { cod: 'Thanh toán bằng tiền mặt (COD)', online: 'Thanh toán online (VNPay)' };
    const PAY_METHOD_FULL = { cod: 'Thanh toán khi nhận hàng (COD)', online: 'Thanh toán online (VNPay)' };
    const label = (s) => (STATUS[s] || {}).label || s;

    // Nút thanh toán: chỉ đơn chờ thanh toán còn hạn, không đếm ngược. Một setInterval ngầm kiểm hạn mọi nút; qua hạn thì gọi onExpire (vẽ lại từ server).
    let onExpire = () => {};
    let onTick = () => {};
    const conHan = (o) => o.trang_thai === 'pending_payment' && o.han_thanh_toan && new Date(o.han_thanh_toan) > Date.now();
    const payButton = (o, size = 'btn-sm', text = 'Thanh toán lại') => (conHan(o)
        ? `<button class="btn btn-primary ${size}" type="button" data-pay="${o.id}" data-han="${esc(o.han_thanh_toan)}">${text}</button>` : '');
    // Hạn thanh toán theo giờ Việt Nam: "23:21 ngày 15/12/2026".
    const payNote = (o) => (conHan(o) ? `Vui lòng thanh toán lại trước ${DH.hanVn(o.han_thanh_toan)}.` : '');
    const tick = () => {
        let expired = false;
        document.querySelectorAll('[data-han]').forEach((b) => {
            if (new Date(b.dataset.han) - Date.now() <= 0) { b.remove(); expired = true; }
        });
        if (expired) setTimeout(() => onExpire(), 1500); // chờ một nhịp để giờ server cũng đã qua hạn
        onTick();
    };
    setInterval(tick, 1000);

    const buyAgainButton = (o, cls = 'btn-outline btn-sm', text = 'Mua lại', withIcon = false) => (canBuyAgain(o)
        ? `<button class="btn ${cls}" type="button" data-buy-again="${o.id}">${withIcon ? icon('refresh') : ''}${esc(text)}</button>` : '');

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

    const reviewActionHtml = (o, i) => {
        if (i.combo_id != null) return '';
        if (i.da_danh_gia) return `<div class="ord-item-review"><span class="badge badge-success">${icon('star')}Đã đánh giá</span></div>`;
        if (o.trang_thai === 'completed' && i.co_the_danh_gia) {
            return `<div class="ord-item-review"><button class="btn btn-outline btn-sm ord-review-btn" type="button" data-review-item="${i.id}" data-review-product="${esc(i.ten)}" data-review-thumb="${esc(i.anh || '')}">${icon('star')}Đánh giá sản phẩm</button></div>`;
        }
        return '';
    };

    // Bảng món của khách: dòng combo liệt kê món bên trong; dòng không có SKU thì không vẽ ô SKU trống.
    const itemsOf = (o) => `<div class="ord-items">${o.dong.map((i) => `<div class="ord-item-row">
            ${DH.thumb(i, 'ord-item-thumb')}
            <div class="ord-item-main"><strong>${esc(i.ten)}</strong>${i.sku ? `<div class="small muted ord-item-sku">${esc(i.sku)}</div>` : ''}
            ${i.thanh_phan ? `<div class="small muted">${i.thanh_phan.map((t) => `${esc(t.ten)} × ${t.so_luong}`).join(', ')}</div>` : ''}
            ${reviewActionHtml(o, i)}</div>
            <span class="small muted ord-item-qty">${money(i.don_gia)} × ${i.so_luong}</span>
            <strong class="ord-item-total">${money(i.thanh_tien)}</strong></div>`).join('')}</div>`;

    const deliveryDetail = (o) => `<div class="ord-meta-list">
        <div class="ord-meta-item">${icon('users')}<div><span class="small muted">Người nhận</span><strong>${esc(o.nguoi_nhan)} · ${esc(o.sdt)}</strong></div></div>
        <div class="ord-meta-item">${icon('truck')}<div><span class="small muted">Địa chỉ</span><span>${esc(o.dia_chi)}, ${esc(o.ten_vung)}</span></div></div>
        <div class="ord-meta-item">${icon('coins')}<div><span class="small muted">Thanh toán</span><span>${esc(PAY_METHOD_FULL[o.phuong_thuc] || o.phuong_thuc)}</span><div class="ord-meta-badge">${DH.payBadge(o.thanh_toan)}</div></div></div>
    </div>`;

    const reasonOf = (o) => (o.ly_do && ['cancelled', 'rejected', 'delivery_failed'].includes(o.trang_thai) ? o.ly_do : '');

    const submittedClaimsHtml = (kn) => {
        const claims = Array.isArray(kn?.da_gui) ? kn.da_gui : [];
        if (!claims.length) return '';
        const stillProcessing = kn.trang_thai_thoi_han === 'HET_HAN' && claims.some((c) => CLAIM_OPEN.includes(c.trang_thai));
        return `${stillProcessing ? '<p class="small muted mt-16 m-0">Khiếu nại đã gửi đúng hạn vẫn tiếp tục được xử lý.</p>' : ''}
            <div class="ord-claim-list mt-16">
                <div class="small muted">Khiếu nại đã gửi (${claims.length})</div>
                ${claims.map((c) => {
                    const st = CLAIM_STATES[c.trang_thai] || [c.trang_thai || '', ''];
                    const reasonLabel = CLAIM_REASONS[c.ly_do] || c.ly_do || 'Khiếu nại';
                    const timeText = thoiDiemVn(c.tao_luc);
                    return `<div class="ord-claim-item">
                        <div class="ord-claim-meta">
                            <strong>Khiếu nại #${esc(c.id)}</strong>
                            <span class="badge ${st[1] ? `badge-${st[1]}` : ''}">${esc(st[0])}</span>
                        </div>
                        <div class="small muted">${esc(reasonLabel)}${timeText ? ` · ${esc(timeText)}` : ''}</div>
                        <a class="ord-link small" href="/khieu-nai?id=${encodeURIComponent(c.id)}">Xem khiếu nại đã gửi</a>
                    </div>`;
                }).join('')}
            </div>`;
    };

    const complaintCardInner = (o) => {
        const kn = o.khieu_nai;
        if (!kn) return '';
        let badgeText = 'Chưa xác định';
        let badgeCls = 'badge-warning';
        let body = '';
        switch (kn.trang_thai_thoi_han) {
            case 'CON_HAN':
                badgeText = 'Còn thời hạn khiếu nại';
                badgeCls = 'badge-warning';
                body = `<div class="summary-list">
                        <div class="summary-row"><span class="muted">Đã giao lúc</span><strong>${esc(thoiDiemVn(kn.giao_thanh_cong_luc))}</strong></div>
                    </div>
                    <div class="ord-deadline-box">
                        <div class="summary-row ord-deadline-row"><span class="muted">Hạn gửi khiếu nại</span><strong class="ord-deadline-value">${esc(thoiDiemVn(kn.han_khieu_nai))}</strong></div>
                        <p class="small muted m-0">${esc(kn.ly_do || 'Thời hạn được tính từ khi giao thành công.')}</p>
                    </div>
                    ${kn.du_dieu_kien ? `<div class="mt-16"><a class="btn btn-outline btn-block ord-complaint-btn" href="/khieu-nai?don_id=${encodeURIComponent(o.id)}" data-complaint-create>${icon('message')}Khiếu nại đơn hàng này</a></div>` : ''}`;
                break;
            case 'DA_CO_KHIEU_NAI':
                badgeText = 'Đã có khiếu nại';
                badgeCls = 'badge-info';
                body = `<div class="summary-list">
                        <div class="summary-row"><span class="muted">Đã giao lúc</span><strong>${esc(thoiDiemVn(kn.giao_thanh_cong_luc))}</strong></div>
                        <div class="summary-row"><span class="muted">Hạn gửi khiếu nại</span><strong>${esc(thoiDiemVn(kn.han_khieu_nai))}</strong></div>
                    </div>
                    <div class="notice notice-info mt-16 m-0">${esc(kn.ly_do || 'Hàng trong đơn đã có khiếu nại đang xử lý hoặc đã được bồi thường, không thể gửi thêm khiếu nại mới.')}</div>`;
                break;
            case 'HET_HAN':
                badgeText = 'Đã hết hạn';
                badgeCls = 'badge-danger';
                body = `<div class="notice notice-danger m-0"><strong>Đã hết thời hạn gửi khiếu nại mới.</strong></div>
                    <div class="summary-list mt-16">
                        ${kn.giao_thanh_cong_luc ? `<div class="summary-row"><span class="muted">Đã giao lúc</span><span>${esc(thoiDiemVn(kn.giao_thanh_cong_luc))}</span></div>` : ''}
                        <div class="summary-row ord-deadline-row ord-deadline-expired"><span class="muted">Hạn khiếu nại</span><strong>${esc(thoiDiemVn(kn.han_khieu_nai))}</strong></div>
                    </div>
                    <p class="small muted mt-16 m-0">${kn.so_gio != null ? `Đã quá ${esc(kn.so_gio)} giờ kể từ khi giao thành công nên không thể gửi khiếu nại mới.` : 'Thời hạn gửi khiếu nại mới đã kết thúc.'}</p>`;
                break;
            case 'CHUA_GIAO':
                badgeText = 'Chưa giao thành công';
                badgeCls = 'badge-warning';
                body = `<p class="m-0">${esc(kn.ly_do || (kn.so_gio != null ? `Bạn có thể gửi khiếu nại trong vòng ${kn.so_gio} giờ kể từ khi đơn được giao thành công.` : 'Chưa xác định được thời hạn khiếu nại.'))}</p>
                    <p class="small muted mt-8 m-0">Thời hạn chỉ bắt đầu tính khi đơn hàng chuyển sang trạng thái đã giao thành công.</p>`;
                break;
            case 'KHONG_AP_DUNG':
                badgeText = 'Chưa đủ điều kiện';
                badgeCls = '';
                body = `<p class="m-0">Đơn hàng chưa đủ điều kiện khiếu nại sau nhận hàng.</p>
                    ${kn.ly_do ? `<p class="small muted mt-8 m-0">${esc(kn.ly_do)}</p>` : ''}`;
                break;
            default:
                badgeText = 'Chưa xác định';
                badgeCls = 'badge-warning';
                body = `<div class="notice notice-warning m-0">${esc(kn.ly_do || 'Chưa xác định được thời hạn khiếu nại do thiếu mốc thời gian giao hàng thành công.')}</div>`;
                break;
        }
        return `<div class="ord-card-head"><h2>Thời hạn khiếu nại</h2><span class="badge ${badgeCls}">${esc(badgeText)}</span></div>
            <div class="ord-card-body">${body}${submittedClaimsHtml(kn)}</div>`;
    };

    const complaintCard = (o) => (o.trang_thai === 'completed' && o.khieu_nai ? `<section class="ord-card" id="complaintWindowCard">${complaintCardInner(o)}</section>` : '');

    const pages = {
        // Màn đặt thành công: tóm tắt đơn vừa tạo và bước tiếp theo.
        async 'ord-placed'() {
            const root = $('#placedRoot');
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
        },

        // Danh sách đơn của khách, lọc theo mã và trạng thái ở trình duyệt.
        async 'ord-my-orders'() {
            const empty = $('#myOrdersEmpty');
            let orders = [];
            let current = '';
            const load = async () => {
                try {
                    orders = await get('/api/don-hang');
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
                        <div><a class="ord-order-code" href="/don-hang-cua-toi/${o.id}">${esc(o.ma)}</a>
                        <span class="small muted">${when(o.ngay_dat)}${o.phuong_thuc ? ' · ' + esc(PAY_METHOD[o.phuong_thuc] || o.phuong_thuc) : ''}</span></div>
                        ${statusBadge(o.trang_thai)}
                    </div>
                    ${o.mon ? `<p class="ord-order-items" title="${esc(o.mon)}">${esc(o.mon)}</p>` : ''}
                    ${reasonOf(o) ? `<p class="ord-order-reason">${esc(reasonOf(o))}</p>` : ''}
                    ${payNote(o) ? `<p class="ord-order-pay">${payNote(o)}</p>` : ''}
                    <div class="ord-order-foot"><span class="small muted">Tổng tiền <strong class="ord-money">${money(o.tong_tien)}</strong></span>
                    <div class="ord-actions">${payButton(o)}${buyAgainButton(o)}<a class="btn btn-ghost btn-sm" href="/don-hang-cua-toi/${o.id}">Chi tiết</a></div></div>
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
            let currentOrder = null;
            let serverOffsetMs = 0;
            let loadSeq = 0;
            let loading = false;
            let lastLoadAt = 0;
            let expiredHandledFor = null;
            let syncTimer = null;

            const checkComplaintExpiry = () => {
                const kn = currentOrder?.khieu_nai;
                if (currentOrder?.trang_thai !== 'completed' || !kn || !kn.trong_thoi_han || !kn.han_khieu_nai) return;
                const deadlineMs = Date.parse(kn.han_khieu_nai);
                if (!Number.isFinite(deadlineMs)) return;
                // Giữ điều kiện biên của backend: NOW(3) <= han_khieu_nai vẫn còn hạn; vượt quá mới hết hạn.
                if (Date.now() + serverOffsetMs <= deadlineMs) return;
                if (expiredHandledFor === kn.han_khieu_nai) return;
                expiredHandledFor = kn.han_khieu_nai;
                currentOrder = {
                    ...currentOrder,
                    khieu_nai: {
                        ...kn,
                        trong_thoi_han: false,
                        du_dieu_kien: false,
                        trang_thai_thoi_han: 'HET_HAN',
                        ly_do: 'Đã hết thời hạn gửi khiếu nại mới.'
                    }
                };
                document.querySelectorAll('[data-complaint-create]').forEach((el) => el.remove());
                const card = $('#complaintWindowCard');
                if (card) card.innerHTML = complaintCardInner(currentOrder);
                if (syncTimer) clearTimeout(syncTimer);
                syncTimer = setTimeout(() => draw(), 1000);
            };

            const draw = async () => {
                if (syncTimer) { clearTimeout(syncTimer); syncTimer = null; }
                const seq = ++loadSeq;
                loading = true;
                try {
                    const o = await get(`/api/don-hang/${id}`);
                    if (seq !== loadSeq) return;
                    lastLoadAt = Date.now();
                    currentOrder = o;
                    const parsedServerNow = o.khieu_nai?.hien_tai_luc ? Date.parse(o.khieu_nai.hien_tai_luc) : NaN;
                    serverOffsetMs = Number.isFinite(parsedServerNow) ? parsedServerNow - Date.now() : 0;
                    $('#detailTitle').textContent = `Đơn hàng #${o.ma}`;
                    $('#detailSub').innerHTML = `${statusBadge(o.trang_thai)}<span class="small muted">Đặt lúc ${when(o.ngay_dat)}</span>`;
                    $('#detailActions').innerHTML = `${payButton(o, '')}${buyAgainButton(o, 'btn-primary', 'Mua lại đơn này', true)}
                        ${o.trang_thai === 'delivered' ? '<button class="btn btn-primary" type="button" id="receiveOrder">Đã nhận hàng</button>' : ''}
                        ${canCancel(o) ? '<button class="btn btn-outline ord-btn-danger" type="button" id="cancelOrder">Hủy đơn</button>' : ''}`;
                    root.innerHTML = `${reasonOf(o) ? `<div class="ord-alert ord-alert-danger">${esc(reasonOf(o))}</div>` : ''}
                        ${payNote(o) ? `<div class="ord-alert ord-alert-warning">${payNote(o)}</div>` : ''}
                        <div class="ord-layout">
                            <div class="ord-stack">
                                <section class="ord-card"><div class="ord-card-head"><h2>Sản phẩm</h2><span class="small muted">${o.dong.length} món</span></div>${itemsOf(o)}
                                    <div class="ord-card-body ord-card-foot">${summary(o)}${PAY_METHOD_NOTE[o.phuong_thuc] ? `<div class="small muted ord-pay-method-note">${esc(PAY_METHOD_NOTE[o.phuong_thuc])}</div>` : ''}</div></section>
                                <section class="ord-card"><div class="ord-card-head"><h2>Tiến trình đơn hàng</h2></div><div class="ord-card-body">${timeline(o)}</div></section>
                            </div>
                            <aside class="ord-stack ord-summary">
                                <section class="ord-card"><div class="ord-card-head"><h2>Giao hàng và thanh toán</h2></div><div class="ord-card-body">${deliveryDetail(o)}</div></section>
                                ${complaintCard(o)}
                            </aside>
                        </div>`;
                    $('#cancelOrder')?.addEventListener('click', () => openModal('cancelModal'));
                    tick();
                    $('#receiveOrder')?.addEventListener('click', async () => {
                        try { await postJson(`/api/don-hang/${id}/xac-nhan-da-nhan`); } catch (err) { toast(err.message, 'error'); }
                        draw();
                    });
                } catch (err) {
                    if (seq !== loadSeq) return;
                    $('#detailActions').innerHTML = '';
                    root.innerHTML = `<div class="ord-card ord-empty"><p>${esc(err.message)}</p><a class="btn btn-outline btn-sm" href="/don-hang-cua-toi">Về danh sách đơn</a></div>`;
                } finally {
                    if (seq === loadSeq) loading = false;
                }
            };
            onExpire = draw;
            onTick = checkComplaintExpiry;
            document.addEventListener('visibilitychange', () => {
                if (document.visibilityState === 'visible' && !loading && Date.now() - lastLoadAt >= 1000) {
                    expiredHandledFor = null;
                    draw();
                }
            });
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
            let reviewItemId = null;
            let reviewRating = 0;
            let submittingReview = false;
            const reviewForm = $('#reviewForm');
            const reviewStars = $('#reviewStars');
            const reviewContent = $('#reviewContent');
            const reviewCount = $('#reviewCharCount');
            const reviewErr = $('#reviewError');
            const reviewSubmitBtn = $('#reviewSubmitBtn');
            const reviewRatingText = $('#reviewRatingText');
            const RATING_LABELS = ['', '1/5 · Rất tệ', '2/5 · Tạm ổn', '3/5 · Bình thường', '4/5 · Hài lòng', '5/5 · Tuyệt vời'];
            const syncReviewStars = (val) => {
                reviewRating = val;
                reviewStars?.querySelectorAll('[data-star]').forEach((btn) => {
                    const star = Number(btn.dataset.star);
                    btn.classList.toggle('is-active', star <= val);
                    btn.setAttribute('aria-pressed', star === val ? 'true' : 'false');
                });
                if (reviewRatingText) reviewRatingText.textContent = RATING_LABELS[val] || 'Chưa chọn số sao';
            };
            const updateReviewCount = () => {
                if (reviewCount && reviewContent) {
                    reviewCount.textContent = `${reviewContent.value.trim().length} / 500 ký tự`;
                }
            };
            const showReviewErr = (msg) => {
                if (!reviewErr) return;
                reviewErr.textContent = msg || '';
                reviewErr.hidden = !msg;
            };
            reviewStars?.addEventListener('click', (e) => {
                const btn = e.target.closest('[data-star]');
                if (!btn) return;
                syncReviewStars(Number(btn.dataset.star));
                showReviewErr('');
            });
            reviewContent?.addEventListener('input', () => {
                updateReviewCount();
                showReviewErr('');
            });
            root.addEventListener('click', (e) => {
                const btn = e.target.closest('[data-review-item]');
                if (!btn) return;
                reviewItemId = Number(btn.dataset.reviewItem);
                const name = btn.dataset.reviewProduct || '';
                const label = $('#reviewProductLabel');
                if (label) label.textContent = name;
                const thumb = $('#reviewProductThumb');
                if (thumb) {
                    const imgUrl = btn.dataset.reviewThumb || '';
                    thumb.innerHTML = `${esc((name || '?').trim().charAt(0).toUpperCase())}${imgUrl ? `<img src="${esc(imgUrl)}" alt="">` : ''}`;
                }
                if (reviewContent) reviewContent.value = '';
                syncReviewStars(0);
                updateReviewCount();
                showReviewErr('');
                openModal('reviewModal');
            });
            reviewForm?.addEventListener('submit', async (e) => {
                e.preventDefault();
                if (submittingReview || !reviewItemId) return;
                const trimmed = reviewContent ? reviewContent.value.trim() : '';
                if (reviewRating < 1 || reviewRating > 5) {
                    showReviewErr('Vui lòng chọn số sao từ 1 đến 5.');
                    return;
                }
                if (trimmed.length > 500) {
                    showReviewErr('Nội dung đánh giá tối đa 500 ký tự.');
                    return;
                }
                submittingReview = true;
                if (reviewSubmitBtn) {
                    reviewSubmitBtn.disabled = true;
                    reviewSubmitBtn.textContent = 'Đang gửi...';
                }
                showReviewErr('');
                try {
                    await postJson('/api/danh-gia', { dong_don_id: reviewItemId, so_sao: reviewRating, noi_dung: trimmed });
                    toast('Đã gửi đánh giá');
                    closeModalFrom(reviewForm);
                    await draw();
                } catch (err) {
                    showReviewErr(err.message || 'Không thể gửi đánh giá.');
                } finally {
                    submittingReview = false;
                    if (reviewSubmitBtn) {
                        reviewSubmitBtn.disabled = false;
                        reviewSubmitBtn.textContent = 'Gửi đánh giá';
                    }
                }
            });
            draw();
        }
    };

    pages[document.body.dataset.page]?.();
})();
