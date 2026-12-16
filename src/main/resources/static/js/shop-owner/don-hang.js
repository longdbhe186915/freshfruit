'use strict';
/*
 * Màn duyệt đơn của chủ shop.
 * LUỒNG: danh sách GET /api/quan-tri/don-hang (lọc ở trình duyệt theo mã, khách, trạng thái, thanh toán; mới nhất trước);
 * chi tiết (?id=) GET /api/quan-tri/don-hang/{id}; duyệt POST .../duyet; từ chối POST .../tu-choi {ly_do}.
 * Server kiểm đơn còn "chờ xác nhận"; từ chối thì nhả hàng đang giữ về kho.
 * Trước khi duyệt: GET .../canh-bao-gia-von; có biến thể vượt giá vốn tối đa thì hiện hộp thoại chỉ có "Xác nhận" hoặc "Không", chưa duyệt thì không gọi POST.
 */
(() => {
    const viewing = new URLSearchParams(location.search).get('id');
    const { when, payBadge, summary, itemsTable, delivery, timeline } = DH;
    let orders = [], rejecting = null, approving = null;

    // Trạng thái có ô thống kê ở đầu trang; bộ lọc luôn có các trạng thái này.
    const STAT_STATUSES = ['pending_confirm', 'pending_payment', 'confirmed', 'rejected'];

    // Bộ lọc trạng thái: mặc định "Mọi trạng thái"; chỉ gồm trạng thái có ô thống kê hoặc đang có đơn,
    // theo thứ tự của STATUS. Giữ lựa chọn đang chọn nếu vẫn còn.
    function drawStatusFilter() {
        const select = $('#adminOrderStatus');
        const keep = select.value;
        const used = new Set([...STAT_STATUSES, ...orders.map((o) => o.trang_thai)]);
        const keys = Object.keys(STATUS).filter((k) => used.has(k));
        select.innerHTML = '<option value="">Mọi trạng thái</option>' + keys
            .map((k) => `<option value="${k}" ${k === keep ? 'selected' : ''}>${STATUS[k].label}</option>`).join('');
    }

    async function load() {
        try {
            orders = await fetch('/api/quan-tri/don-hang').then((r) => r.json());
        } catch {
            toast('Không tải được danh sách đơn', 'error');
        }
        drawStatusFilter();
        viewing ? await openView(viewing) : draw();
    }

    function draw() {
        const count = (s) => orders.filter((o) => o.trang_thai === s).length;
        $('#statPendingConfirm').textContent = count('pending_confirm');
        $('#statPendingPayment').textContent = count('pending_payment');
        $('#statConfirmed').textContent = count('confirmed');
        $('#statRejected').textContent = count('rejected');
        const q = $('#adminOrderSearch').value;
        const st = $('#adminOrderStatus').value;
        const pay = $('#adminOrderPay').value;
        // Giữ thứ tự server trả: đơn mới nhất trước.
        const list = orders.filter((o) => khopTuKhoa(`${o.ma} ${o.khach || ''}`, q)
            && (!st || o.trang_thai === st) && (!pay || o.phuong_thuc === pay));
        $('#adminOrderCount').textContent = `${list.length} đơn`;
        $('#adminOrderPagination').innerHTML = '';
        $('#adminOrderTableBody').innerHTML = list.length ? list.map((o) => `<tr>
            <td><strong>${esc(o.ma)}</strong><div class="small muted">${when(o.ngay_dat)}</div></td>
            <td>${esc(o.khach || o.nguoi_nhan)}<div class="small muted">${esc(o.ten_vung)}</div></td>
            <td>${o.phuong_thuc === 'cod' ? 'COD' : 'VNPay'}<div>${payBadge(o.thanh_toan)}</div></td>
            <td><strong>${money(o.tong_tien)}</strong></td><td>${statusBadge(o.trang_thai)}</td>
            <td class="cell-actions"><a class="btn btn-outline btn-sm" href="?id=${o.id}">Xem</a>
                ${o.trang_thai === 'pending_confirm' ? `<button class="btn btn-primary btn-sm" type="button" data-approve="${o.id}">Duyệt</button>
                <button class="btn btn-danger btn-sm" type="button" data-reject="${o.id}" data-code="${esc(o.ma)}">Từ chối</button>` : ''}</td></tr>`).join('')
            : '<tr><td colspan="6" class="empty-state">Không có đơn phù hợp.</td></tr>';
    }

    async function openView(id) {
        $('#adminOrderList').hidden = true;
        $('#adminOrderDetail').hidden = false;
        try {
            const o = await fetch(`/api/quan-tri/don-hang/${encodeURIComponent(id)}`).then((r) => (r.ok ? r.json() : Promise.reject()));
            $('#adminOrderTitle').textContent = `Đơn ${o.ma}`;
            $('#adminOrderBody').innerHTML = `${o.trang_thai === 'rejected' ? `<div class="notice notice-danger">Lý do từ chối: ${esc(o.ly_do)}</div>` : ''}
                ${delivery(o)}<div class="mt-16">${itemsTable(o)}</div><div class="mt-16">${summary(o)}</div>
                <h3 class="mt-24">Lịch sử trạng thái</h3><div class="mt-16">${timeline(o)}</div>`;
            $('#adminOrderActions').innerHTML = '<a class="btn btn-outline" href="?">Về danh sách</a>' + (o.trang_thai === 'pending_confirm'
                ? `<button class="btn btn-danger" type="button" data-reject="${o.id}" data-code="${esc(o.ma)}">Từ chối</button>
                   <button class="btn btn-primary" type="button" data-approve="${o.id}">Duyệt đơn</button>` : '');
        } catch {
            $('#adminOrderBody').innerHTML = '<div class="card empty-state">Không tìm thấy đơn này. <a href="?">Về danh sách</a></div>';
        }
    }

    async function approveOrder(id) {
        try {
            await postJson(`/api/quan-tri/don-hang/${id}/duyet`);
            toast('Đã duyệt đơn, đơn chuyển sang kho.');
        } catch (err) {
            toast(err.message, 'error');
        }
        load();
    }

    // Mỗi biến thể vượt giá vốn tối đa: liệt kê các lô đơn này sẽ lấy, lô vượt được đánh dấu.
    const costWarningHtml = (w) => `<div class="callout warning"><strong>${esc(w.ten_san_pham)} ${esc(w.quy_cach)}</strong> (${esc(w.sku)}), giá vốn tối đa ${money(w.gia_tran)}/${esc(w.don_vi_gia)}
        <ul>${w.lo.map((l) => `<li>${esc(l.so_goi)} gói lô ${esc(l.ma_lo)}, giá vốn ${money(l.gia_von)}/${esc(w.don_vi_gia)}${l.vuot ? ` <strong>(vượt ${money(l.gia_von - w.gia_tran)})</strong>` : ''}</li>`).join('')}</ul></div>`;

    document.addEventListener('click', async (e) => {
        const approve = e.target.closest('[data-approve]');
        const reject = e.target.closest('[data-reject]');
        if (approve) {
            let warnings = [];
            try {
                warnings = await fetch(`/api/quan-tri/don-hang/${approve.dataset.approve}/canh-bao-gia-von`).then((r) => (r.ok ? r.json() : []));
            } catch { /* không lấy được cảnh báo thì vẫn cho duyệt như cũ */ }
            if (warnings.length) {
                approving = approve.dataset.approve;
                $('#costWarnBody').innerHTML = warnings.map(costWarningHtml).join('');
                openModal('costWarnModal');
            } else {
                await approveOrder(approve.dataset.approve);
            }
        } else if (e.target.closest('#costWarnOk')) {
            closeModalFrom(e.target);
            await approveOrder(approving);
        } else if (reject) {
            rejecting = reject.dataset.reject;
            $('#rejectForm').reset();
            $('#rejectCode').textContent = reject.dataset.code;
            openModal('rejectModal');
        }
    });

    $('#rejectForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const reason = $('#rejectReason').value.trim();
        if (reason.length < 5) return toast('Nhập lý do từ chối (ít nhất 5 ký tự)', 'error');
        try {
            await postJson(`/api/quan-tri/don-hang/${rejecting}/tu-choi`, { ly_do: reason });
            toast('Đã từ chối đơn, hàng giữ được nhả về kho.');
        } catch (err) {
            toast(err.message, 'error');
        }
        closeModalFrom($('#rejectForm'));
        load();
    });

    ['adminOrderSearch', 'adminOrderStatus', 'adminOrderPay'].forEach((id) => $(`#${id}`).addEventListener('input', draw));
    load();
})();
