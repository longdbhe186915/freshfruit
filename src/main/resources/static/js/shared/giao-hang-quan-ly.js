'use strict';
/*
 * Màn quản lý giao hàng dùng chung cho nhân viên kho (/staff/giao-hang) và chủ shop (/shop-owner/giao-hang):
 * đơn chờ xuất và vận đơn, kiểm phiếu nhặt/xuất kho, phân công, bàn giao, hẹn lại và hoàn kho.
 * LUỒNG: GET /api/quan-tri/hang-doi-xuat, /van-don, /nhan-vien-giao-hang; lọc nhóm/trạng thái tại giao diện.
 * phân công: POST /api/quan-tri/van-don/{id}/phan-cong {nhan_vien_id};
 * bàn giao: POST /api/quan-tri/van-don/{id}/ban-giao; hẹn lại: /giao-lai; hoàn kho: /hoan-kho (DeliveryController -> DeliveryService).
 */
(() => {
    const icon = (name) => `<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><use href="/images/ui/admin-icons.svg#${name}"></use></svg>`;
    const params = new URLSearchParams(location.search);
    if (params.has('id')) return;
    const STATE = {
        cho_xuat: ['Chờ xuất kho', 'warning'],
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
    const fmtTime = (v) => {
        if (!v) return '';
        const d = new Date(v);
        if (Number.isNaN(d.getTime())) return '';
        const t = d.toLocaleTimeString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour12: false });
        const day = d.toLocaleDateString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' });
        return `${t} · ${day}`;
    };
    const vnDayKey = (v) => {
        if (!v) return '';
        const d = new Date(v);
        return Number.isNaN(d.getTime()) ? '' : d.toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
    };
    const initials = (name) => {
        const parts = String(name ?? '').trim().split(/\s+/).filter(Boolean);
        if (!parts.length) return 'KH';
        if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
        return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
    };
    const norm = (v) => String(v ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase();
    const canHandOver = (s) => s.trang_thai === 'assigned' && Boolean(s.nhan_vien_id) && Boolean(s.phan_cong_luc) && !s.ban_giao_luc;
    const STAGES = {
        all: ['Tất cả', null],
        cho_xuat: ['Chờ xuất kho', ['cho_xuat']],
        ban_giao: ['Chờ bàn giao', ['created', 'assigned']],
        dang_giao: ['Đang giao', ['handed_over', 'in_transit', 'rescheduled', 'failed']],
        hoan_kho: ['Hoàn kho', ['returning']],
        hoan_tat: ['Hoàn tất', ['delivered', 'returned']]
    };
    let staff = [];
    let rows = [];
    let searchQuery = '';
    let requestedOrder = params.get('don');
    let stage = requestedOrder ? 'cho_xuat' : 'all';
    let loadRequest = 0;
    let pickRequest = 0;
    const inStage = (s, key = stage) => !STAGES[key][1] || STAGES[key][1].includes(s.trang_thai);
    const newestFirst = (a, b) => (Date.parse(b.ngay_dat) || 0) - (Date.parse(a.ngay_dat) || 0)
        || Number(b.don_id || b.id) - Number(a.don_id || a.id) || Number(b.id) - Number(a.id);

    $('#ngocActions').innerHTML = `<button class="btn btn-outline" type="button" data-refresh-shipments>${icon('refresh')}Làm mới</button>`;

    async function readJson(url, list = true) {
        const res = await fetch(url, { headers: { Accept: 'application/json' } });
        if (res.redirected) throw new Error('Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.');
        const data = res.headers.get('Content-Type')?.includes('application/json') ? await res.json() : null;
        if (!res.ok) throw new Error(data?.message || 'Không tải được dữ liệu giao hàng.');
        if (list ? !Array.isArray(data) : !data || typeof data !== 'object' || Array.isArray(data)) throw new Error('Không tải được dữ liệu giao hàng.');
        return data;
    }

    function renderStats() {
        const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' });
        const stats = [
            ['is-blue', 'box', 'Đơn chờ xuất kho', (s) => s.trang_thai === 'cho_xuat'],
            ['is-amber', 'users', 'Chờ phân công / bàn giao', (s) => ['created', 'assigned'].includes(s.trang_thai)],
            ['is-green', 'truck', 'Đang giao / cần xử lý', (s) => inStage(s, 'dang_giao')],
            ['is-danger', 'return', 'Chờ nhận hoàn kho', (s) => s.trang_thai === 'returning']
        ];
        $('#ngocStats').innerHTML = stats.map(([tone, code, label, pred]) => {
            const matched = rows.filter(pred);
            const todayCount = matched.filter((s) => vnDayKey(s.ngay_dat) === today).length;
            return `<div class="card stat-card delivery-stat ${tone}">
                <div class="delivery-stat-body">
                    <div class="value">${matched.length}</div>
                    <div class="label">${label}</div>
                    <div class="delivery-stat-sub">${todayCount} đơn hôm nay</div>
                </div>
                <span class="delivery-stat-chip" aria-hidden="true">${icon(code)}</span>
            </div>`;
        }).join('');
    }

    function renderStages() {
        $('#ngocStages').innerHTML = Object.entries(STAGES).map(([key, [label]]) =>
            `<button class="${stage === key ? 'active' : ''}" type="button" data-delivery-stage="${key}" aria-pressed="${stage === key}">${label} (${rows.filter(s => inStage(s, key)).length})</button>`
        ).join('');
    }

    function renderTable() {
        const q = norm(searchQuery).trim();
        const status = $('#shipStatus').value;
        const candidates = rows.filter(s => inStage(s) && (!status || s.trang_thai === status));
        const visible = q ? candidates.filter((s) => norm(`${s.ma_van_don || ''} ${s.ma_don} ${s.nguoi_nhan} ${s.sdt} ${s.dia_chi} ${s.ten_vung} ${s.nhan_vien || ''}`).includes(q)) : candidates;
        const countEl = $('#shipCount');
        if (countEl) countEl.textContent = `Hiển thị ${visible.length} / ${candidates.length} đơn · Mới nhất trước`;
        $('#ngocContent').innerHTML = visible.length ? `<div class="card"><div class="table-wrap"><table class="data-table">
            <thead><tr><th>Vận đơn &amp; đơn hàng</th><th>Người nhận</th><th>Đặt lúc</th><th>Thanh toán</th><th>Trạng thái</th><th>Nhân viên giao</th><th>Thao tác</th></tr></thead>
            <tbody>${visible.map((s) => `<tr>
                <td><div class="delivery-cell-code"><strong>${s.cho_xuat ? 'Chưa tạo' : esc(s.ma_van_don)}</strong><span class="small muted">${esc(s.ma_don)}</span></div></td>
                <td><div class="delivery-cell-recipient"><span class="delivery-avatar" aria-hidden="true">${esc(initials(s.nguoi_nhan))}</span><div class="delivery-recipient-info"><strong>${esc(s.nguoi_nhan)}</strong><span class="small muted">${esc(s.sdt || '—')}</span><span class="small muted">${esc(s.dia_chi || '')}${s.ten_vung ? `, ${esc(s.ten_vung)}` : ''}</span></div></div></td>
                <td class="nowrap"><div class="delivery-cell-time"><span>${esc(fmtTime(s.ngay_dat) || '—')}</span>${s.hen_lai_luc ? `<span class="small muted">Hẹn lại: ${esc(fmtTime(s.hen_lai_luc))}</span>` : ''}</div></td>
                <td class="nowrap"><div class="delivery-cell-pay">${s.phuong_thuc === 'cod' ? `<span class="delivery-pay-tag is-cod">COD</span><strong>${money(s.tong_tien)}</strong>` : '<span class="delivery-pay-tag is-online">Đã trả online</span>'}</div></td>
                <td>${badge(s.trang_thai)}${s.ban_giao_luc ? `<div class="small muted">Bàn giao: ${esc(fmtTime(s.ban_giao_luc))}</div>` : ''}${s.yeu_cau_hoan_luc ? `<div class="small muted">Yêu cầu hoàn: ${esc(fmtTime(s.yeu_cau_hoan_luc))}</div>` : ''}${s.so_lan_giao ? `<div class="small muted">${s.so_lan_giao} lần giao</div>` : ''}</td>
                <td>${s.nhan_vien ? `<span class="delivery-driver-chip">${icon('driver')}${esc(s.nhan_vien)}</span>` : '<span class="muted">Chưa phân công</span>'}</td>
                <td><div class="ngoc-actions">${s.cho_xuat ? `<button class="btn btn-primary btn-sm" type="button" data-export-order="${s.don_id}">Kiểm hàng và xuất kho</button>` : `<a class="btn btn-outline btn-sm" href="?id=${encodeURIComponent(s.id)}">Xem chi tiết</a>`}${['created', 'assigned'].includes(s.trang_thai) ? `<select class="select" data-assign="${s.id}" aria-label="Chọn nhân viên giao"><option value="">Chọn nhân viên...</option>
                    ${staff.map((u) => `<option value="${u.id}" ${u.id === s.nhan_vien_id ? 'selected' : ''}>${esc(u.ten)}</option>`).join('')}</select>` : ''}${canHandOver(s) ? `<button class="btn btn-primary btn-sm" type="button" data-handover="${s.id}">Xác nhận bàn giao</button>` : ''}${s.trang_thai === 'failed' ? `${s.ly_do_that_bai !== 'refused' ? `<button class="btn btn-primary btn-sm" type="button" data-reschedule="${s.id}">Hẹn giao lại</button>` : ''}<button class="btn btn-danger btn-sm" type="button" data-return-request="${s.id}">Yêu cầu hoàn kho</button>` : ''}${s.trang_thai === 'returning' ? `<button class="btn btn-primary btn-sm" type="button" data-receive-return="${s.id}">Kho nhận hàng hoàn</button>` : ''}</div></td></tr>`).join('')}</tbody></table></div></div>`
            : `<div class="card empty-state">${q ? 'Không có đơn khớp từ khóa tìm kiếm.' : 'Chưa có đơn trong nhóm này.'}</div>`;
    }

    async function load() {
        const request = ++loadRequest;
        $('#ngocContent').innerHTML = '<div class="card empty-state" role="status">Đang tải đơn hàng và vận đơn...</div>';
        try {
            const [people, shipments, queue] = await Promise.all([
                readJson('/api/quan-tri/nhan-vien-giao-hang'),
                readJson('/api/quan-tri/van-don'),
                readJson('/api/quan-tri/hang-doi-xuat')
            ]);
            if (request !== loadRequest) return false;
            staff = people;
            rows = [...queue.map(o => ({ ...o, id: `order-${o.don_id}`, cho_xuat: true,
                trang_thai: 'cho_xuat', nguoi_nhan: o.nguoi_nhan || o.khach })), ...shipments].sort(newestFirst);
        } catch (err) {
            if (request !== loadRequest) return false;
            $('#ngocStats').innerHTML = '';
            $('#ngocStages').innerHTML = '';
            $('#ngocContent').innerHTML = `<div class="card empty-state"><p role="alert">${esc(err.message || 'Không tải được danh sách vận đơn.')}</p>
                <button class="btn btn-outline mt-16" type="button" data-retry-shipments>Thử lại</button></div>`;
            return false;
        }
        renderStats();
        renderStages();
        renderTable();
        if (requestedOrder) {
            const id = requestedOrder;
            requestedOrder = null;
            const order = rows.find(s => s.cho_xuat && String(s.don_id) === id);
            if (order) await pickOrder(order);
            else toast('Đơn không còn trong hàng đợi xuất kho. Kiểm tra trong danh sách vận đơn.', 'warning');
        }
        return true;
    }

    async function pickOrder(order) {
        const request = ++pickRequest;
        $('#ngocTitle').textContent = 'Kiểm tra xuất kho';
        $('#ngocBody').innerHTML = '<p role="status">Đang tải danh sách hàng cần nhặt...</p>';
        openModal('ngocModal');
        try {
            const slip = await readJson(`/api/quan-tri/don-hang/${encodeURIComponent(order.don_id)}/phieu-nhat`, false);
            if (request !== pickRequest || $('#ngocTitle').textContent !== 'Kiểm tra xuất kho') return;
            if (!Array.isArray(slip.dong) || !slip.dong.length) throw new Error('Đơn không còn hàng giữ để xuất. Vui lòng làm mới danh sách.');
            $('#ngocBody').innerHTML = `<form id="ngocExportForm">
                <p>Kiểm hàng thực tế của đơn <strong>${esc(slip.ma_don)}</strong> theo các lô và số lượng dưới đây trước khi xác nhận.</p>
                <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Sản phẩm</th><th>Lô</th><th>Hạn dùng</th><th>Số lượng</th></tr></thead>
                <tbody>${slip.dong.map(d => `<tr><td>${esc(d.sku)}</td><td>${esc(d.ten_san_pham)}</td><td>${esc(d.ma_lo)}</td><td>${esc(fmtDate(d.han_dung))}</td><td>${esc(d.so_luong)}</td></tr>`).join('')}</tbody></table></div>
                <p id="exportError" class="notice notice-danger mt-16" role="alert" hidden></p>
                <div class="modal-footer modal-footer-flat"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit" id="exportSubmit">Xác nhận xuất kho</button></div></form>`;
            let sending = false;
            let completed = false;
            const finishExport = (message, shipment) => {
                completed = true;
                if (request === pickRequest) closeModalFrom($('#exportSubmit'));
                stage = !shipment || ['created', 'assigned'].includes(shipment.trang_thai) ? 'ban_giao' : 'all';
                searchQuery = '';
                $('#shipSearch').value = '';
                $('#shipStatus').value = '';
                toast(message);
            };
            $('#ngocExportForm').addEventListener('submit', async e => {
                e.preventDefault();
                if (sending || completed) return;
                sending = true;
                const button = $('#exportSubmit');
                const error = $('#exportError');
                button.disabled = true;
                button.textContent = '\u0110ang xu\u1ea5t kho...';
                error.hidden = true;
                let refreshed = false;
                try {
                    const result = await postJson(`/api/quan-tri/don-hang/${encodeURIComponent(order.don_id)}/xuat-kho`, {});
                    if (!Number.isSafeInteger(Number(result?.van_don_id)) || Number(result.van_don_id) <= 0) throw new Error('Ch\u01b0a nh\u1eadn \u0111\u01b0\u1ee3c m\u00e3 v\u1eadn \u0111\u01a1n. H\u00e3y l\u00e0m m\u1edbi danh s\u00e1ch tr\u01b0\u1edbc khi th\u1eed l\u1ea1i.');
                    finishExport('\u0110\u00e3 xu\u1ea5t kho v\u00e0 t\u1ea1o v\u1eadn \u0111\u01a1n. Ch\u1ecdn nh\u00e2n vi\u00ean giao, sau \u0111\u00f3 x\u00e1c nh\u1eadn b\u00e0n giao.');
                } catch (err) {
                    // A lost response or another operator may have completed export; verify before allowing retry.
                    refreshed = await load();
                    const shipment = refreshed && rows.find(s => !s.cho_xuat && String(s.don_id) === String(order.don_id));
                    if (shipment) {
                        finishExport('\u0110\u01a1n \u0111\u00e3 xu\u1ea5t kho v\u00e0 c\u00f3 v\u1eadn \u0111\u01a1n. Danh s\u00e1ch \u0111\u00e3 \u0111\u01b0\u1ee3c c\u1eadp nh\u1eadt.', shipment);
                        renderStages();
                        renderTable();
                    } else {
                        error.textContent = err.message || 'Kh\u00f4ng xu\u1ea5t kho \u0111\u01b0\u1ee3c.';
                        error.hidden = false;
                    }
                } finally {
                    sending = completed;
                    button.disabled = completed;
                    button.textContent = completed ? '\u0110\u00e3 xu\u1ea5t kho' : 'X\u00e1c nh\u1eadn xu\u1ea5t kho';
                }
                if (!refreshed) await load();
            });
        } catch (err) {
            if (request !== pickRequest || $('#ngocTitle').textContent !== 'Kiểm tra xuất kho') return;
            $('#ngocBody').innerHTML = `<p class="notice notice-danger" role="alert">${esc(err.message || 'Không tải được phiếu nhặt.')}</p><div class="modal-footer modal-footer-flat"><button class="btn btn-outline" type="button" data-modal-close>Đóng</button></div>`;
        }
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
        const stageButton = e.target.closest('[data-delivery-stage]');
        if (stageButton && STAGES[stageButton.dataset.deliveryStage]) {
            stage = stageButton.dataset.deliveryStage;
            $('#shipStatus').value = '';
            renderStages();
            renderTable();
            return;
        }
        const exportButton = e.target.closest('[data-export-order]');
        if (exportButton && !exportButton.disabled) {
            const order = rows.find(s => s.cho_xuat && String(s.don_id) === String(exportButton.dataset.exportOrder));
            if (order) return pickOrder(order);
            return;
        }
        const scheduleBtn = e.target.closest('[data-reschedule]');
        if (scheduleBtn && !scheduleBtn.disabled) {
            const shipment = rows.find(item => String(item.id) === String(scheduleBtn.dataset.reschedule));
            if (shipment && shipment.ly_do_that_bai !== 'refused') schedule(shipment);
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

    $('#ngocToolbar').innerHTML = `<div class="search delivery-search">${icon('search')}<input class="input" id="shipSearch" type="search" aria-label="Tìm đơn hàng hoặc vận đơn" placeholder="Tìm mã đơn, vận đơn, khách, SĐT..."></div><select class="select" id="shipStatus" aria-label="Lọc trạng thái"><option value="">Mọi trạng thái</option>
        ${Object.entries(STATE).map(([k, v]) => `<option value="${k}">${v[0]}</option>`).join('')}</select><span class="spacer"></span><span class="muted small" id="shipCount"></span>`;
    $('#shipSearch').addEventListener('input', (e) => { searchQuery = e.target.value; renderTable(); });
    $('#shipStatus').addEventListener('change', renderTable);
    load();
})();
