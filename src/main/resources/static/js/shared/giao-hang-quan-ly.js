'use strict';
/*
 * Màn quản lý giao hàng dùng chung cho nhân viên kho (/staff/giao-hang) và chủ shop (/shop-owner/giao-hang):
 * danh sách vận đơn, phân công nhân viên giao, xác nhận bàn giao, hẹn giao lại và yêu cầu hoàn kho.
 * LUỒNG: GET /api/quan-tri/van-don?trangThai= và GET /api/quan-tri/nhan-vien-giao-hang;
 * phân công: POST /api/quan-tri/van-don/{id}/phan-cong {nhan_vien_id};
 * bàn giao: POST /api/quan-tri/van-don/{id}/ban-giao; hẹn lại: /giao-lai; hoàn kho: /hoan-kho (DeliveryController -> DeliveryService).
 */
(() => {
    if (new URLSearchParams(location.search).has('id')) return;
    const STATE = {
        created: ['Chờ phân công', 'warning'],
        assigned: ['Đã phân công', 'info'],
        handed_over: ['Đã bàn giao', 'info'],
        in_transit: ['Đang giao', 'info'],
        delivered: ['Đã giao', 'success'],
        failed: ['Giao thất bại', 'danger'],
        rescheduled: ['Hẹn giao lại', 'warning'],
        returning: ['Chờ hoàn kho', 'warning'],
        returned: ['Đã hoàn về', 'danger']
    };
    const badge = (s) => `<span class="badge badge-${(STATE[s] || ['', 'info'])[1]}">${esc((STATE[s] || [s])[0])}</span>`;
    const fmtTime = (v) => v ? new Date(v).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' }) : '';
    const norm = (v) => String(v ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase();
    const canHandOver = (s) => s.trang_thai === 'assigned' && Boolean(s.nhan_vien_id) && Boolean(s.phan_cong_luc) && !s.ban_giao_luc;
    let staff = [];
    let rows = [];
    let searchQuery = '';

    $('#ngocActions').innerHTML = '<button class="btn btn-outline" type="button" data-refresh-shipments>Làm mới</button>';

    async function readJson(url) {
        const res = await fetch(url, { headers: { Accept: 'application/json' } });
        if (res.redirected) throw new Error('Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.');
        const data = res.headers.get('Content-Type')?.includes('application/json') ? await res.json() : null;
        if (!res.ok) throw new Error(data?.message || 'Không tải được dữ liệu giao hàng.');
        if (!Array.isArray(data)) throw new Error('Không tải được dữ liệu giao hàng.');
        return data;
    }

    function renderStats() {
        $('#ngocStats').innerHTML = `
            <div class="card stat-card"><div><div class="value">${rows.length}</div><div class="label">Tổng vận đơn</div></div></div>
            <div class="card stat-card"><div><div class="value">${rows.filter((s) => ['created', 'assigned'].includes(s.trang_thai)).length}</div><div class="label">Chờ phân công / bàn giao</div></div></div>
            <div class="card stat-card"><div><div class="value">${rows.filter((s) => ['handed_over', 'in_transit', 'rescheduled'].includes(s.trang_thai)).length}</div><div class="label">Đang giao / hẹn lại</div></div></div>
            <div class="card stat-card"><div><div class="value">${rows.filter((s) => ['failed', 'returning', 'returned'].includes(s.trang_thai)).length}</div><div class="label">Thất bại / hoàn kho</div></div></div>`;
    }

    function renderTable() {
        const q = norm(searchQuery).trim();
        const visible = q ? rows.filter((s) => norm(`${s.ma_van_don} ${s.ma_don} ${s.nguoi_nhan} ${s.sdt} ${s.dia_chi} ${s.ten_vung} ${s.nhan_vien || ''}`).includes(q)) : rows;
        const countEl = $('#shipCount');
        if (countEl) countEl.textContent = `${visible.length} / ${rows.length} vận đơn`;
        $('#ngocContent').innerHTML = visible.length ? `<div class="card"><div class="table-wrap"><table class="data-table">
            <thead><tr><th>Vận đơn</th><th>Đơn</th><th>Người nhận</th><th>Giao</th><th>Tiền thu COD</th><th>Trạng thái</th><th>Nhân viên</th><th>Thao tác</th></tr></thead>
            <tbody>${visible.map((s) => `<tr><td class="nowrap">${esc(s.ma_van_don)}</td><td class="nowrap">${esc(s.ma_don)}</td>
                <td>${esc(s.nguoi_nhan)}<div class="small muted">${esc(s.sdt)} · ${esc(s.dia_chi)}, ${esc(s.ten_vung)}</div></td>
                <td class="nowrap">${fmtDate(s.ngay_giao)}${s.hen_lai_luc ? `<div class="small">Hẹn lại: ${esc(fmtTime(s.hen_lai_luc))}</div>` : ''}</td><td class="nowrap">${s.phuong_thuc === 'cod' ? money(s.tong_tien) : 'Đã trả online'}</td>
                <td>${badge(s.trang_thai)}${s.ban_giao_luc ? `<div class="small muted">Bàn giao: ${esc(fmtTime(s.ban_giao_luc))}</div>` : ''}${s.yeu_cau_hoan_luc ? `<div class="small muted">Yêu cầu hoàn: ${esc(fmtTime(s.yeu_cau_hoan_luc))}</div>` : ''}${s.so_lan_giao ? `<div class="small muted">${s.so_lan_giao} lần giao</div>` : ''}</td><td>${esc(s.nhan_vien || '—')}</td>
                <td><div class="ngoc-actions"><a class="btn btn-outline btn-sm" href="?id=${encodeURIComponent(s.id)}">Xem chi tiết</a>${['created', 'assigned'].includes(s.trang_thai) ? `<select class="select" data-assign="${s.id}" aria-label="Chọn nhân viên giao"><option value="">Chọn nhân viên...</option>
                    ${staff.map((u) => `<option value="${u.id}" ${u.id === s.nhan_vien_id ? 'selected' : ''}>${esc(u.ten)}</option>`).join('')}</select>` : ''}${canHandOver(s) ? `<button class="btn btn-primary btn-sm" type="button" data-handover="${s.id}">Xác nhận bàn giao</button>` : ''}${s.trang_thai === 'failed' ? `<button class="btn btn-primary btn-sm" type="button" data-reschedule="${s.id}">Hẹn giao lại</button><button class="btn btn-danger btn-sm" type="button" data-return-request="${s.id}">Yêu cầu hoàn kho</button>` : ''}${s.trang_thai === 'returning' ? `<button class="btn btn-primary btn-sm" type="button" data-receive-return="${s.id}">Kho nhận hàng hoàn</button>` : ''}</div></td></tr>`).join('')}</tbody></table></div></div>`
            : `<div class="card empty-state">${rows.length ? 'Không có vận đơn khớp từ khóa tìm kiếm.' : 'Chưa có vận đơn. Vận đơn được tạo khi kho xuất hàng cho đơn.'}</div>`;
    }

    async function load() {
        const status = $('#shipStatus').value;
        $('#ngocContent').innerHTML = '<div class="card empty-state" role="status">Đang tải danh sách vận đơn...</div>';
        try {
            [staff, rows] = await Promise.all([
                readJson('/api/quan-tri/nhan-vien-giao-hang'),
                readJson(`/api/quan-tri/van-don${status ? `?trangThai=${encodeURIComponent(status)}` : ''}`)
            ]);
        } catch (err) {
            $('#ngocStats').innerHTML = '';
            $('#ngocContent').innerHTML = `<div class="card empty-state"><p role="alert">${esc(err.message || 'Không tải được danh sách vận đơn.')}</p>
                <button class="btn btn-outline mt-16" type="button" data-retry-shipments>Thử lại</button></div>`;
            return;
        }
        renderStats();
        renderTable();
    }

    function schedule(s) {
        $('#ngocTitle').textContent = 'Hẹn giao lại';
        $('#ngocBody').innerHTML = `<form id="ngocScheduleForm"><p>Hẹn giao lại <strong>${esc(s.ma_van_don)}</strong> cho ${esc(s.nhan_vien || 'nhân viên hiện tại')}.</p>
            <div class="field mt-16"><label for="scheduleTime">Ngày giờ giao lại (giờ Việt Nam)</label><input class="input" type="datetime-local" id="scheduleTime" required></div>
            <div class="field mt-16"><label for="scheduleReason">Lý do hẹn lại</label><textarea class="textarea" id="scheduleReason" maxlength="500" required></textarea></div>
            <div class="modal-footer modal-footer-flat"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit" id="scheduleSubmit">Lưu lịch hẹn</button></div></form>`;
        $('#ngocScheduleForm').addEventListener('submit', async e => {
            e.preventDefault();
            const btn = $('#scheduleSubmit');
            if (btn.disabled) return;
            const value = $('#scheduleTime').value;
            const appointment = new Date(`${value}:00+07:00`);
            const reason = $('#scheduleReason').value.trim();
            if (!value || !Number.isFinite(appointment.getTime()) || appointment.getTime() <= Date.now()) {
                toast('Chọn ngày giờ giao lại trong tương lai (giờ Việt Nam).', 'error'); return;
            }
            if (!reason || reason.length > 500) { toast('Nhập lý do tối đa 500 ký tự.', 'error'); return; }
            btn.disabled = true;
            try {
                await postJson(`/api/quan-tri/van-don/${encodeURIComponent(s.id)}/giao-lai`, {
                    hen_lai_luc: appointment.toISOString(), ly_do: reason, lan_giao: s.so_lan_giao
                });
                closeModalFrom(btn);
                toast('Đã lưu lịch hẹn giao lại');
            } catch (err) {
                toast(err.message || 'Không lưu được lịch hẹn.', 'error');
            } finally { btn.disabled = false; }
            await load();
        });
        openModal('ngocModal');
    }

    function requestReturn(s, triggerBtn) {
        $('#ngocTitle').textContent = 'Yêu cầu hoàn kho';
        $('#ngocBody').innerHTML = `<form id="ngocReturnForm" novalidate>
            <p>Vận đơn <strong>${esc(s.ma_van_don)}</strong> · Người giao: <strong>${esc(s.nhan_vien || '—')}</strong></p>
            <div class="field mt-16"><label for="returnReason">Lý do hoàn kho</label><textarea class="textarea" id="returnReason" maxlength="500" required></textarea></div>
            <p class="text-danger small mt-16" id="returnError" role="alert" hidden></p>
            <div class="modal-footer modal-footer-flat"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit" id="returnSubmit">Xác nhận hoàn kho</button></div></form>`;
        $('#ngocReturnForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const btn = $('#returnSubmit');
            const errBox = $('#returnError');
            if (btn.disabled) return;
            const reason = $('#returnReason').value.trim();
            if (!reason || reason.length > 500) {
                const msg = 'Nhập lý do hoàn kho (tối đa 500 ký tự).';
                errBox.textContent = msg;
                errBox.hidden = false;
                toast(msg, 'error');
                return;
            }
            errBox.hidden = true;
            errBox.textContent = '';
            btn.disabled = true;
            btn.textContent = 'Đang gửi...';
            if (triggerBtn) triggerBtn.disabled = true;
            try {
                await postJson(`/api/quan-tri/van-don/${encodeURIComponent(s.id)}/hoan-kho`, {
                    ly_do: reason,
                    lan_giao: s.so_lan_giao
                });
                closeModalFrom(btn);
                toast('Đã gửi yêu cầu hoàn kho');
            } catch (err) {
                const msg = err.message || 'Không gửi được yêu cầu hoàn kho.';
                errBox.textContent = msg;
                errBox.hidden = false;
                toast(msg, 'error');
            } finally {
                btn.disabled = false;
                btn.textContent = 'Xác nhận hoàn kho';
                if (triggerBtn) triggerBtn.disabled = false;
            }
            await load();
        });
        openModal('ngocModal');
    }

    function confirmHandOver(s, triggerBtn) {
        $('#ngocTitle').textContent = 'Xác nhận bàn giao';
        $('#ngocBody').innerHTML = `<form id="ngocHandoverForm"><p>Xác nhận kho đã bàn giao vận đơn <strong>${esc(s.ma_van_don)}</strong> cho nhân viên <strong>${esc(s.nhan_vien || '')}</strong>?</p>
            <p class="small muted">Sau khi xác nhận bàn giao sẽ không thể đổi nhân viên giao trên màn hình này.</p>
            <div class="modal-footer modal-footer-flat"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit" id="ngocHandoverSubmit">Xác nhận bàn giao</button></div></form>`;
        let sending = false;
        $('#ngocHandoverForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            if (sending) return;
            sending = true;
            const submitBtn = $('#ngocHandoverSubmit');
            submitBtn.disabled = true;
            submitBtn.textContent = 'Đang xác nhận...';
            triggerBtn.disabled = true;
            try {
                await postJson(`/api/quan-tri/van-don/${encodeURIComponent(s.id)}/ban-giao`, {
                    nhan_vien_id: s.nhan_vien_id,
                    phan_cong_luc: s.phan_cong_luc
                });
                closeModalFrom(submitBtn);
                toast('Đã xác nhận bàn giao');
            } catch (err) {
                closeModalFrom(submitBtn);
                toast(err.message || 'Không xác nhận bàn giao được.', 'error');
            } finally {
                sending = false;
                triggerBtn.disabled = false;
                submitBtn.disabled = false;
            }
            await load();
        });
        openModal('ngocModal');
    }

    document.addEventListener('change', async (e) => {
        const pick = e.target.closest('[data-assign]');
        if (!pick || !pick.value) return;
        pick.disabled = true;
        try {
            await postJson(`/api/quan-tri/van-don/${encodeURIComponent(pick.dataset.assign)}/phan-cong`, { nhan_vien_id: Number(pick.value) });
            toast('Đã phân công');
        } catch (err) {
            toast(err.message || 'Không phân công được.', 'error');
        } finally {
            pick.disabled = false;
        }
        await load();
    });

    document.addEventListener('click', (e) => {
        if (e.target.closest('[data-retry-shipments]') || e.target.closest('[data-refresh-shipments]')) { load(); return; }
        const scheduleBtn = e.target.closest('[data-reschedule]');
        if (scheduleBtn && !scheduleBtn.disabled) {
            const shipment = rows.find(item => String(item.id) === String(scheduleBtn.dataset.reschedule));
            if (shipment) schedule(shipment);
            return;
        }
        const returnBtn = e.target.closest('[data-return-request]');
        if (returnBtn && !returnBtn.disabled) {
            const shipment = rows.find(item => String(item.id) === String(returnBtn.dataset.returnRequest));
            if (shipment) requestReturn(shipment, returnBtn);
            return;
        }
        const btn = e.target.closest('[data-handover]');
        if (!btn || btn.disabled) return;
        const s = rows.find((item) => String(item.id) === String(btn.dataset.handover));
        if (s) confirmHandOver(s, btn);
    });

    $('#ngocToolbar').innerHTML = `<div class="search"><input class="input" id="shipSearch" type="search" aria-label="Tìm vận đơn" placeholder="Tìm mã vận đơn, đơn hàng, khách, SĐT..."></div><select class="select" id="shipStatus" aria-label="Lọc trạng thái vận đơn"><option value="">Mọi trạng thái</option>
        ${Object.entries(STATE).map(([k, v]) => `<option value="${k}">${v[0]}</option>`).join('')}</select><span class="spacer"></span><span class="muted small" id="shipCount"></span>`;
    $('#shipSearch').addEventListener('input', (e) => { searchQuery = e.target.value; renderTable(); });
    $('#shipStatus').addEventListener('change', load);
    load();
})();
