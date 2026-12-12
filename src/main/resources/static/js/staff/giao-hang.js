'use strict';
/*
 * Màn quản lý giao hàng của nhân viên kho: danh sách vận đơn, phân công nhân viên giao.
 * LUỒNG: GET /api/quan-tri/van-don?trangThai= và GET /api/quan-tri/nhan-vien-giao-hang;
 * phân công: POST /api/quan-tri/van-don/{id}/phan-cong {nhan_vien_id} (GiaoHangController -> GiaoHangService).
 */
(() => {
    const STATE = { created: ['Chờ phân công', 'warning'], assigned: ['Đã phân công', 'info'], in_transit: ['Đang giao', 'info'],
        delivered: ['Đã giao', 'success'], failed: ['Giao thất bại', 'danger'], returned: ['Đã hoàn về', 'danger'] };
    const badge = (s) => `<span class="badge badge-${(STATE[s] || ['', ''])[1]}">${esc((STATE[s] || [s])[0])}</span>`;
    let staff = [];

    async function load() {
        const status = $('#shipStatus').value;
        [staff] = [await fetch('/api/quan-tri/nhan-vien-giao-hang').then((r) => r.json())];
        const rows = await fetch(`/api/quan-tri/van-don${status ? `?trangThai=${status}` : ''}`).then((r) => r.json());
        $('#ngocContent').innerHTML = rows.length ? `<div class="card"><div class="table-wrap"><table class="data-table">
            <thead><tr><th>Vận đơn</th><th>Đơn</th><th>Người nhận</th><th>Giao</th><th>Tiền thu COD</th><th>Trạng thái</th><th>Nhân viên</th><th>Thao tác</th></tr></thead>
            <tbody>${rows.map((s) => `<tr><td>${esc(s.ma_van_don)}</td><td>${esc(s.ma_don)}</td>
                <td>${esc(s.nguoi_nhan)}<div class="small muted">${esc(s.sdt)} · ${esc(s.dia_chi)}, ${esc(s.ten_vung)}</div></td>
                <td>${fmtDate(s.ngay_giao)}</td><td>${s.phuong_thuc === 'cod' ? money(s.tong_tien) : 'Đã trả online'}</td>
                <td>${badge(s.trang_thai)}${s.so_lan_giao ? `<div class="small muted">${s.so_lan_giao} lần giao</div>` : ''}</td><td>${esc(s.nhan_vien || '—')}</td>
                <td>${['created', 'assigned'].includes(s.trang_thai) ? `<select class="select" data-assign="${s.id}"><option value="">Chọn nhân viên...</option>
                    ${staff.map((u) => `<option value="${u.id}" ${u.id === s.nhan_vien_id ? 'selected' : ''}>${esc(u.ten)}</option>`).join('')}</select>` : ''}</td></tr>`).join('')}</tbody></table></div></div>`
            : '<div class="card empty-state">Chưa có vận đơn. Vận đơn được tạo khi kho xuất hàng cho đơn.</div>';
    }

    document.addEventListener('change', async (e) => {
        const pick = e.target.closest('[data-assign]');
        if (!pick || !pick.value) return;
        try {
            await postJson(`/api/quan-tri/van-don/${pick.dataset.assign}/phan-cong`, { nhan_vien_id: Number(pick.value) });
            toast('Đã phân công');
        } catch (err) {
            toast(err.message, 'error');
        }
        load();
    });

    $('#ngocToolbar').innerHTML = `<select class="select" id="shipStatus"><option value="">Mọi trạng thái</option>
        ${Object.entries(STATE).map(([k, v]) => `<option value="${k}">${v[0]}</option>`).join('')}</select>`;
    $('#shipStatus').addEventListener('change', load);
    load();
})();
