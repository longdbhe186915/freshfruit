'use strict';
/*
 * Màn của nhân viên giao hàng: đơn được phân công, bắt đầu giao (khi kho đã xác nhận bàn giao), ghi kết quả.
 * LUỒNG: GET /api/giao-hang; bắt đầu: POST /api/giao-hang/{id}/bat-dau;
 * ghi kết quả: POST /api/giao-hang/anh rồi POST /api/giao-hang/{id}/hoan-tat {ket_qua, ly_do_that_bai?, anh[], ghi_chu?, cod_thu?}.
 * Thành công cần ảnh bằng chứng, thất bại cần lý do: server từ chối nếu thiếu.
 */
(() => {
    if (new URLSearchParams(location.search).has('id')) return;
    const icon = (name) => `<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><use href="/images/ui/admin-icons.svg#${name}"></use></svg>`;
    const FAIL = { customer_absent: 'Khách vắng mặt', wrong_address: 'Sai địa chỉ', refused: 'Khách từ chối nhận', other: 'Lý do khác' };
    const STATE = {
        assigned: ['Chờ kho bàn giao', 'warning'],
        handed_over: ['Đã bàn giao', 'info'],
        in_transit: ['Đang giao', 'info'],
        failed: ['Giao thất bại', 'danger'],
        rescheduled: ['Hẹn giao lại', 'warning'],
        returning: ['Chờ hoàn kho', 'warning'],
        delivered: ['Đã giao', 'success'],
        returned: ['Đã hoàn kho', 'info']
    };
    const FILTERS = [
        ['all', 'Tất cả'],
        ['ready', 'Sẵn sàng giao'],
        ['in_transit', 'Đang giao'],
        ['waiting', 'Chờ kho']
    ];
    const HISTORY_FILTERS = [['all', 'Tất cả'], ['delivered', 'Đã giao'], ['returned', 'Đã hoàn kho']];
    const isHistory = (s) => ['delivered', 'returned'].includes(s.trang_thai);
    const scopeRows = () => rows.filter(s => isHistory(s) === (activeTab === 'history'));
    const norm = (v) => String(v ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase();
    const isReadyAppointment = (s) => s.trang_thai === 'rescheduled' && Boolean(s.hen_lai_luc) && new Date(s.hen_lai_luc).getTime() <= Date.now();
    const inGroup = (s, group) => {
        if (group === 'all') return true;
        if (['delivered', 'returned'].includes(group)) return s.trang_thai === group;
        if (group === 'in_transit') return s.trang_thai === 'in_transit';
        if (group === 'ready') return s.trang_thai === 'handed_over' || s.trang_thai === 'rescheduled';
        if (group === 'waiting') return ['assigned', 'failed', 'returning'].includes(s.trang_thai);
        return true;
    };
    const stateBadge = (status) => {
        const [label, tone] = STATE[status] || [status, 'info'];
        return `<span class="badge badge-${tone}">${esc(label)}</span>`;
    };
    const cardTone = (s) => {
        if (s.trang_thai === 'in_transit') return ' delivery-card-active';
        if (s.trang_thai === 'handed_over' || isReadyAppointment(s)) return ' delivery-card-ready';
        return '';
    };
    const statusNotice = (s) => {
        const blocks = [];
        if (s.hen_lai_luc) {
            blocks.push(`<div class="notice notice-info">Lịch giao lại (giờ Việt Nam): <strong>${esc(new Date(s.hen_lai_luc).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' }))}</strong></div>`);
        }
        if (s.trang_thai === 'returning') {
            blocks.push(`<div class="notice notice-warning"><strong>Chờ hoàn kho:</strong> mang hàng về kho để bàn giao lại.${s.yeu_cau_hoan_ly_do ? `<br>Lý do: ${esc(s.yeu_cau_hoan_ly_do)}` : ''}</div>`);
        } else if (s.trang_thai === 'assigned') {
            blocks.push('<div class="delivery-hint">Chờ kho bàn giao hàng trước khi bắt đầu giao.</div>');
        } else if (s.trang_thai === 'failed') {
            blocks.push(s.ly_do_that_bai === 'refused'
                ? '<div class="delivery-hint">Kh\u00e1ch t\u1eeb ch\u1ed1i nh\u1eadn. Ch\u1edd kho y\u00eau c\u1ea7u ho\u00e0n kho.</div>'
                : '<div class="delivery-hint">Ch\u1edd kho h\u1eb9n l\u1ecbch giao l\u1ea1i ho\u1eb7c y\u00eau c\u1ea7u ho\u00e0n kho.</div>');
        } else if (s.trang_thai === 'rescheduled' && !isReadyAppointment(s)) {
            blocks.push('<div class="delivery-hint">Chưa đến giờ hẹn giao lại. Nút bắt đầu sẽ tự mở khi tới giờ.</div>');
        }
        return blocks.join('');
    };
    const actions = (s) => {
        const detail = `<a class="btn btn-neutral" href="?id=${encodeURIComponent(s.id)}${isHistory(s) ? '&tab=history' : ''}">Xem chi tiết</a>`;
        if (s.trang_thai === 'in_transit') {
            return `${detail}<div class="delivery-actions-main has-two"><button class="btn btn-danger-outline" type="button" data-fail="${s.id}">Giao thất bại</button><button class="btn btn-primary" type="button" data-done="${s.id}">Giao thành công</button></div>`;
        }
        if (s.trang_thai === 'handed_over') {
            return `${detail}<div class="delivery-actions-main"><button class="btn btn-primary" type="button" data-start="${s.id}">Bắt đầu giao</button></div>`;
        }
        if (s.trang_thai === 'rescheduled') {
            const ready = isReadyAppointment(s);
            return `${detail}<div class="delivery-actions-main"><button class="btn btn-primary" type="button" data-start="${s.id}" ${ready ? '' : 'disabled'}>Bắt đầu giao lại</button></div>`;
        }
        return detail;
    };

    let rows = [];
    let activeTab = new URLSearchParams(location.search).get('tab') === 'history' ? 'history' : 'active';
    let activeFilter = 'all';
    let searchQuery = '';
    let appointmentTimer;

    $('#ngocActions').innerHTML = `<button class="btn btn-neutral" type="button" data-refresh-assigned>${icon('refresh')}Làm mới</button>`;

    function renderStats() {
        const activeCount = rows.filter(s => !isHistory(s)).length;
        const readyCount = rows.filter(s => s.trang_thai === 'handed_over' || isReadyAppointment(s)).length;
        const transitCount = rows.filter(s => s.trang_thai === 'in_transit').length;
        const codTotal = rows
            .filter(s => s.phuong_thuc === 'cod' && ['assigned', 'handed_over', 'in_transit', 'rescheduled'].includes(s.trang_thai))
            .reduce((sum, s) => sum + Number(s.tong_tien || 0), 0);
        $('#ngocStats').innerHTML = `
            <div class="card stat-card delivery-stat-card is-blue"><div class="delivery-stat-copy"><span class="label">Đơn đang xử lý</span><strong class="value">${activeCount} đơn</strong></div><span class="delivery-stat-badge" aria-hidden="true">${icon('clipboard')}</span></div>
            <div class="card stat-card delivery-stat-card is-green${readyCount ? ' is-highlight' : ''}"><div class="delivery-stat-copy"><span class="label">Sẵn sàng đi giao</span><strong class="value">${readyCount} đơn</strong></div><span class="delivery-stat-badge" aria-hidden="true">${icon('box')}</span></div>
            <div class="card stat-card delivery-stat-card is-neutral${transitCount ? ' is-highlight' : ''}"><div class="delivery-stat-copy"><span class="label">Đang giao</span><strong class="value">${transitCount} đơn</strong></div><span class="delivery-stat-badge" aria-hidden="true">${icon('truck')}</span></div>
            <div class="card stat-card delivery-stat-card is-cod"><div class="delivery-stat-copy"><span class="label">COD cần thu</span><strong class="value">${money(codTotal)}</strong></div><span class="delivery-stat-badge" aria-hidden="true">${icon('coins')}</span></div>`;
    }

    function renderToolbar() {
        $('#ngocTabs').innerHTML = [['active', 'Đang xử lý'], ['history', 'Lịch sử']].map(([key, label]) =>
            `<button class="delivery-tab${activeTab === key ? ' active' : ''}" type="button" data-delivery-tab="${key}" aria-pressed="${activeTab === key}">${label} (${rows.filter(s => isHistory(s) === (key === 'history')).length})</button>`).join('');
        const scoped = scopeRows();
        $('#ngocToolbar').innerHTML = `
            <div class="delivery-filters" role="group" aria-label="Lọc theo trạng thái">
                ${(activeTab === 'history' ? HISTORY_FILTERS : FILTERS).map(([key, label]) => {
                    const count = scoped.filter(s => inGroup(s, key)).length;
                    return `<button class="chip${activeFilter === key ? ' active' : ''}" type="button" data-filter="${key}" aria-pressed="${activeFilter === key}">${label} (${count})</button>`;
                }).join('')}
            </div>
            <div class="search delivery-search">
                ${icon('search')}
                <label class="sr-only" for="driverSearch">Tìm kiếm vận đơn</label>
                <input class="input" id="driverSearch" type="search" placeholder="Tìm mã vận đơn, đơn hàng, khách, SĐT..." value="${esc(searchQuery)}">
            </div>
            <span class="spacer"></span>
            <span class="muted small" id="driverCount"></span>`;
    }

    function filteredRows() {
        const q = norm(searchQuery).trim();
        return scopeRows().filter((s) => {
            if (!inGroup(s, activeFilter)) return false;
            if (!q) return true;
            return norm(`${s.ma_van_don} ${s.ma_don} ${s.nguoi_nhan} ${s.sdt} ${s.dia_chi} ${s.ten_vung}`).includes(q);
        });
    }

    async function load() {
        clearTimeout(appointmentTimer);
        const refreshBtn = $('[data-refresh-assigned]');
        if (refreshBtn) {
            refreshBtn.disabled = true;
            refreshBtn.textContent = 'Đang tải...';
        }
        try {
            const res = await fetch('/api/giao-hang?gomLichSu=true', { headers: { Accept: 'application/json' } });
            if (res.redirected) throw new Error('Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.');
            const data = res.headers.get('Content-Type')?.includes('application/json') ? await res.json() : null;
            if (!res.ok) throw new Error(data?.message || 'Không tải được danh sách giao hàng.');
            if (!Array.isArray(data)) throw new Error('Không tải được danh sách giao hàng.');
            rows = data;
        } catch (err) {
            $('#ngocStats').innerHTML = '';
            $('#ngocToolbar').innerHTML = '';
            $('#ngocTabs').innerHTML = '';
            $('#ngocContent').innerHTML = `<div class="card empty-state"><p role="alert">${esc(err.message || 'Không tải được đơn được phân công.')}</p>
                <button class="btn btn-outline mt-16" type="button" data-retry-assigned>Thử lại</button></div>`;
            return;
        } finally {
            if (refreshBtn) {
                refreshBtn.disabled = false;
                refreshBtn.innerHTML = `${icon('refresh')}Làm mới`;
            }
        }
        renderToolbar();
        render();
    }

    function render() {
        clearTimeout(appointmentTimer);
        renderStats();
        const visible = filteredRows();
        const countEl = $('#driverCount');
        if (countEl) countEl.textContent = `${visible.length} / ${scopeRows().length} đơn`;

        if (!scopeRows().length) {
            $('#ngocContent').innerHTML = `<div class="card empty-state">${activeTab === 'history' ? 'Chưa có đơn đã giao hoặc đã hoàn kho.' : 'Không có đơn đang xử lý.'}</div>`;
        } else if (!visible.length) {
            $('#ngocContent').innerHTML = `<div class="card empty-state"><p>Không có vận đơn nào khớp bộ lọc hiện tại.</p>
                <button class="btn btn-outline mt-16" type="button" data-reset-filter>Xem tất cả đơn</button></div>`;
        } else {
            $('#ngocContent').innerHTML = `<div class="delivery-grid">${visible.map((s) => `<article class="card delivery-card${cardTone(s)}">
                <div class="delivery-card-head">
                    <div class="delivery-head-left">
                        <span class="delivery-card-chip" aria-hidden="true">${icon('box')}</span>
                        <div>
                            <div class="delivery-code">${esc(s.ma_van_don)}</div>
                            <div class="delivery-order-ref">Đơn ${esc(s.ma_don)}</div>
                        </div>
                    </div>
                    ${stateBadge(s.trang_thai)}
                </div>
                <div class="delivery-card-body">
                    <div class="delivery-recipient">
                        <div class="delivery-recipient-row">
                            <span class="delivery-avatar" aria-hidden="true">${icon('users')}</span>
                            <div class="delivery-recipient-main">
                                <span class="delivery-recipient-name">${esc(s.nguoi_nhan)}</span>
                                <div class="delivery-address">${esc(s.dia_chi)}, ${esc(s.ten_vung)}</div>
                            </div>
                            <a class="delivery-phone" href="tel:${esc(s.sdt)}">Gọi ${esc(s.sdt)}</a>
                        </div>
                    </div>
                    <div class="delivery-meta">
                        <div class="delivery-meta-item">
                            <span class="delivery-meta-label">${icon('clipboard')}Ngày giao</span>
                            <span class="delivery-meta-value">${fmtDate(s.ngay_giao)}</span>
                        </div>
                        <div class="delivery-meta-item">
                            <span class="delivery-meta-label">${icon('coins')}${s.phuong_thuc === 'cod' ? (s.trang_thai === 'delivered' ? 'COD đã thu' : s.trang_thai === 'returned' ? 'Giá trị COD của đơn' : 'Thu hộ (COD)') : 'Thanh toán'}</span>
                            <span class="delivery-meta-value ${s.phuong_thuc === 'cod' ? 'is-cod' : 'is-paid'}">${s.phuong_thuc === 'cod' ? money(s.tong_tien) : 'Đã trả online'}</span>
                        </div>
                    </div>
                    ${statusNotice(s)}
                </div>
                <div class="delivery-card-actions">${actions(s)}</div>
            </article>`).join('')}</div>`;
        }

        const upcoming = rows.filter(s => s.trang_thai === 'rescheduled').map(s => new Date(s.hen_lai_luc).getTime())
            .filter(t => t > Date.now());
        if (upcoming.length) appointmentTimer = setTimeout(render, Math.min(Math.min(...upcoming) - Date.now() + 50, 2147483647));
    }

    const modal = (title, body, onSubmit, { submitLabel = 'Xác nhận', submitClass = 'btn-primary' } = {}) => {
        $('#ngocTitle').textContent = title;
        $('#ngocBody').innerHTML = `<form id="ngocForm" novalidate>${body}
            <div class="modal-footer delivery-modal-footer">
                <button class="btn btn-neutral" type="button" data-modal-close>Hủy</button>
                <button class="btn ${submitClass}" type="submit" id="ngocSubmitBtn">${esc(submitLabel)}</button>
            </div></form>`;
        $('#ngocForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const submitBtn = $('#ngocSubmitBtn');
            if (submitBtn.disabled) return;
            submitBtn.disabled = true;
            submitBtn.textContent = 'Đang xử lý...';
            try {
                await onSubmit($('#ngocForm'));
                closeModalFrom($('#ngocForm'));
                toast('Đã ghi kết quả');
                await load();
            } catch (err) {
                toast(err.message || 'Không ghi được kết quả.', 'error');
            } finally {
                submitBtn.disabled = false;
                submitBtn.textContent = submitLabel;
            }
        });
        openModal('ngocModal');
    };

    // Tải từng ảnh lên server (multipart có CSRF), nhận lại đường dẫn để gửi kèm kết quả.
    async function upload(file) {
        const token = document.querySelector('meta[name="_csrf"]')?.content;
        const header = document.querySelector('meta[name="_csrf_header"]')?.content;
        const body = new FormData();
        body.append('file', file);
        const res = await fetch('/api/giao-hang/anh', { method: 'POST', headers: token ? { [header]: token } : {}, body });
        const data = await res.json();
        if (!res.ok) throw new Error(data.message || 'Không tải được ảnh');
        return data.url;
    }

    document.addEventListener('input', (e) => {
        if (e.target.id !== 'driverSearch') return;
        searchQuery = e.target.value;
        render();
    });

    document.addEventListener('click', async (e) => {
        const refresh = e.target.closest('[data-refresh-assigned]');
        if (refresh) { await load(); return; }
        const retry = e.target.closest('[data-retry-assigned]');
        if (retry) { await load(); return; }
        const tabBtn = e.target.closest('[data-delivery-tab]');
        if (tabBtn) {
            activeTab = tabBtn.dataset.deliveryTab === 'history' ? 'history' : 'active';
            activeFilter = 'all';
            renderToolbar();
            render();
            return;
        }
        const filterBtn = e.target.closest('[data-filter]');
        if (filterBtn) {
            activeFilter = filterBtn.dataset.filter || 'all';
            renderToolbar();
            render();
            return;
        }
        const resetBtn = e.target.closest('[data-reset-filter]');
        if (resetBtn) {
            activeFilter = 'all';
            searchQuery = '';
            renderToolbar();
            render();
            return;
        }
        const start = e.target.closest('[data-start]');
        const done = e.target.closest('[data-done]');
        const fail = e.target.closest('[data-fail]');
        if (start) {
            if (start.disabled) return;
            const prevText = start.textContent;
            start.disabled = true;
            start.textContent = 'Đang bắt đầu...';
            try {
                await postJson(`/api/giao-hang/${encodeURIComponent(start.dataset.start)}/bat-dau`);
                toast('Đã bắt đầu giao');
                await load();
            } catch (err) {
                toast(err.message || 'Không thể bắt đầu giao.', 'error');
            } finally {
                start.disabled = false;
                start.textContent = prevText;
            }
        } else if (done) {
            const shipment = rows.find(s => String(s.id) === String(done.dataset.done));
            if (!shipment) { toast('Không tìm thấy vận đơn. Vui lòng tải lại.', 'error'); return; }
            const cod = shipment.phuong_thuc === 'cod';
            modal('Giao thành công', `${cod ? `<div class="notice notice-info">Số tiền COD cần thu: <strong>${money(shipment.tong_tien)}</strong></div>
                <div class="field"><label for="codCollected">Số tiền COD thực tế đã thu (đ)</label>
                <input class="input" id="codCollected" type="number" inputmode="decimal" min="0" step="0.01" placeholder="Nhập số tiền đã nhận" required></div>` : '<div class="notice notice-info">Đơn thanh toán online, không thu COD.</div>'}
                <div class="field mt-16"><label for="proof">Ảnh bằng chứng giao hàng</label>
                <input class="input" id="proof" type="file" accept="image/jpeg,image/png,image/webp" multiple required>
                <small>Chọn ít nhất 1 ảnh (JPG, PNG hoặc WEBP).</small></div>
                <div class="field mt-16"><label for="note">Ghi chú</label><input class="input" id="note" maxlength="500" placeholder="Ghi chú thêm nếu có"></div>`,
            async (form) => {
                let collected;
                if (cod) {
                    const value = $('#codCollected', form).value.trim();
                    if (!/^\d+(\.\d{1,2})?$/.test(value)) throw new Error('Nhập số tiền COD không âm, tối đa 2 chữ số thập phân.');
                    collected = Number(value);
                    if (!Number.isFinite(collected) || collected !== Number(shipment.tong_tien)) {
                        throw new Error(`Số tiền thực thu phải bằng ${money(shipment.tong_tien)}.`);
                    }
                }
                const files = Array.from($('#proof', form).files);
                if (!files.length) throw new Error('Cần ít nhất một ảnh bằng chứng.');
                const anh = [];
                for (const f of files) anh.push(await upload(f));
                await postJson(`/api/giao-hang/${encodeURIComponent(done.dataset.done)}/hoan-tat`, {
                    ket_qua: 'success', anh, ghi_chu: $('#note', form).value.trim() || null,
                    ...(cod ? { cod_thu: collected } : {})
                });
            }, { submitLabel: 'Xác nhận giao thành công', submitClass: 'btn-primary' });
        } else if (fail) {
            modal('Giao thất bại', `<div class="field"><label for="why">Lý do thất bại</label><select class="select" id="why">
                ${Object.entries(FAIL).map(([k, v]) => `<option value="${k}">${v}</option>`).join('')}</select></div>
                <div class="field mt-16"><label for="note">Ghi chú</label><input class="input" id="note" maxlength="500" placeholder="Mô tả chi tiết tình trạng giao hàng"></div>`,
            (form) => postJson(`/api/giao-hang/${encodeURIComponent(fail.dataset.fail)}/hoan-tat`, { ket_qua: 'failed', ly_do_that_bai: $('#why', form).value, ghi_chu: $('#note', form).value.trim() || null }),
            { submitLabel: 'Xác nhận giao thất bại', submitClass: 'btn-danger' });
        }
    });

    load();
})();
