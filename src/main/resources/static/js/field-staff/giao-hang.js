'use strict';
/*
 * Màn của nhân viên giao hàng: đơn được phân công, bắt đầu giao (khi kho đã xác nhận bàn giao), ghi kết quả.
 * LUỒNG: GET /api/giao-hang; bắt đầu: POST /api/giao-hang/{id}/bat-dau;
 * ghi kết quả: POST /api/giao-hang/anh rồi POST /api/giao-hang/{id}/hoan-tat {ket_qua, ly_do_that_bai?, anh[], ghi_chu?, cod_thu?}.
 * Thành công cần ảnh bằng chứng, thất bại cần lý do: server từ chối nếu thiếu.
 */
(() => {
    if (new URLSearchParams(location.search).has('id')) return;
    const FAIL = { customer_absent: 'Khách vắng mặt', wrong_address: 'Sai địa chỉ', refused: 'Khách từ chối nhận', other: 'Lý do khác' };
    const STATE = {
        assigned: ['Chờ kho bàn giao', 'warning'],
        handed_over: ['Đã bàn giao', 'info'],
        in_transit: ['Đang giao', 'info'],
        failed: ['Giao thất bại', 'danger'],
        rescheduled: ['Hẹn giao lại', 'warning'],
        returning: ['Chờ hoàn kho', 'warning']
    };
    const stateBadge = (status) => {
        const [label, tone] = STATE[status] || [status, 'info'];
        return `<span class="badge badge-${tone}">${esc(label)}</span>`;
    };
    const actions = (s) => {
        const detail = `<a class="btn btn-outline" href="?id=${encodeURIComponent(s.id)}">Xem chi tiết</a>`;
        if (s.trang_thai === 'in_transit') {
            return `${detail}<button class="btn btn-primary" type="button" data-done="${s.id}">Giao thành công</button><button class="btn btn-danger" type="button" data-fail="${s.id}">Giao thất bại</button>`;
        }
        if (s.trang_thai === 'handed_over') {
            return `${detail}<button class="btn btn-primary" type="button" data-start="${s.id}">Bắt đầu giao</button>`;
        }
        if (s.trang_thai === 'failed') {
            return `${detail}<span class="small muted">Chờ kho hẹn lịch giao lại</span>`;
        }
        if (s.trang_thai === 'rescheduled') {
            const ready = s.hen_lai_luc && new Date(s.hen_lai_luc).getTime() <= Date.now();
            return `${detail}<button class="btn btn-primary" type="button" data-start="${s.id}" ${ready ? '' : 'disabled'}>Bắt đầu giao lại</button>${ready ? '' : '<span class="small muted">Chưa đến giờ hẹn</span>'}`;
        }
        if (s.trang_thai === 'assigned') {
            return `${detail}<span class="small muted">Chờ kho bàn giao</span>`;
        }
        if (s.trang_thai === 'returning') {
            return `${detail}<span class="small muted">Chờ hoàn kho</span>`;
        }
        return detail;
    };
    let rows = [];
    let appointmentTimer;

    async function load() {
        clearTimeout(appointmentTimer);
        $('#ngocStats').innerHTML = '';
        try {
            const res = await fetch('/api/giao-hang', { headers: { Accept: 'application/json' } });
            if (res.redirected) throw new Error('Phiên đăng nhập đã hết. Vui lòng đăng nhập lại.');
            const data = res.headers.get('Content-Type')?.includes('application/json') ? await res.json() : null;
            if (!res.ok) throw new Error(data?.message || 'Không tải được danh sách giao hàng.');
            if (!Array.isArray(data)) throw new Error('Không tải được danh sách giao hàng.');
            rows = data;
        } catch (err) {
            $('#ngocContent').innerHTML = `<div class="card empty-state"><p role="alert">${esc(err.message || 'Không tải được đơn được phân công.')}</p>
                <button class="btn btn-outline mt-16" type="button" data-retry-assigned>Thử lại</button></div>`;
            return;
        }
        render();
    }

    function render() {
        clearTimeout(appointmentTimer);
        $('#ngocContent').innerHTML = rows.length ? rows.map((s) => `<article class="card"><div class="card-body">
            <div class="row row-between"><strong>${esc(s.ma_van_don)} · ${esc(s.ma_don)}</strong>
                ${stateBadge(s.trang_thai)}</div>
            <p>${esc(s.nguoi_nhan)} · <a href="tel:${esc(s.sdt)}">${esc(s.sdt)}</a><br>${esc(s.dia_chi)}, ${esc(s.ten_vung)}</p>
            <p class="small muted">Giao ngày ${fmtDate(s.ngay_giao)} · ${s.phuong_thuc === 'cod' ? `Thu COD <strong>${money(s.tong_tien)}</strong>` : 'Đã thanh toán online'}</p>
            ${s.hen_lai_luc ? `<p>Lịch giao lại (giờ Việt Nam): <strong>${esc(new Date(s.hen_lai_luc).toLocaleString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' }))}</strong></p>` : ''}
            ${s.trang_thai === 'returning' ? `<div class="notice notice-warning"><strong>Chờ hoàn kho:</strong> mang hàng về kho để bàn giao lại.${s.yeu_cau_hoan_ly_do ? `<br>Lý do: ${esc(s.yeu_cau_hoan_ly_do)}` : ''}</div>` : ''}
            <div class="row row-wrap">${actions(s)}</div>
            </div></article>`).join('') : '<div class="card empty-state">Chưa có đơn nào được phân công cho bạn.</div>';
        const upcoming = rows.filter(s => s.trang_thai === 'rescheduled').map(s => new Date(s.hen_lai_luc).getTime())
            .filter(t => t > Date.now());
        if (upcoming.length) appointmentTimer = setTimeout(render, Math.min(Math.min(...upcoming) - Date.now() + 50, 2147483647));
    }

    const modal = (title, body, onSubmit) => {
        $('#ngocTitle').textContent = title;
        $('#ngocBody').innerHTML = `<form id="ngocForm" novalidate>${body}<div class="row mt-16"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit" id="ngocSubmitBtn">Xác nhận</button></div></form>`;
        $('#ngocForm').addEventListener('submit', async (e) => {
            e.preventDefault();
            const submitBtn = $('#ngocSubmitBtn');
            if (submitBtn.disabled) return;
            submitBtn.disabled = true;
            try {
                await onSubmit($('#ngocForm'));
                closeModalFrom($('#ngocForm'));
                toast('Đã ghi kết quả');
            } catch (err) {
                toast(err.message || 'Không ghi được kết quả.', 'error');
            } finally {
                submitBtn.disabled = false;
            }
            await load();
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

    document.addEventListener('click', async (e) => {
        const retry = e.target.closest('[data-retry-assigned]');
        if (retry) { await load(); return; }
        const start = e.target.closest('[data-start]');
        const done = e.target.closest('[data-done]');
        const fail = e.target.closest('[data-fail]');
        if (start) {
            if (start.disabled) return;
            start.disabled = true;
            try {
                await postJson(`/api/giao-hang/${encodeURIComponent(start.dataset.start)}/bat-dau`);
                toast('Đã bắt đầu giao');
            } catch (err) {
                toast(err.message || 'Không thể bắt đầu giao.', 'error');
            } finally {
                start.disabled = false;
            }
            await load();
        } else if (done) {
            const shipment = rows.find(s => String(s.id) === String(done.dataset.done));
            if (!shipment) { toast('Không tìm thấy vận đơn. Vui lòng tải lại.', 'error'); return; }
            const cod = shipment.phuong_thuc === 'cod';
            modal('Giao thành công', `${cod ? `<div class="notice notice-info">Số tiền COD cần thu: <strong>${money(shipment.tong_tien)}</strong></div>
                <div class="field"><label for="codCollected">Số tiền COD thực tế đã thu (đ)</label>
                <input class="input" id="codCollected" type="number" inputmode="decimal" min="0" step="0.01" placeholder="Nhập số tiền đã nhận" required></div>` : '<p class="muted">Đơn thanh toán online, không thu COD.</p>'}
                <div class="field"><label for="proof">Ảnh bằng chứng giao hàng</label>
                <input class="input" id="proof" type="file" accept="image/jpeg,image/png,image/webp" multiple required></div>
                <div class="field"><label for="note">Ghi chú</label><input class="input" id="note" maxlength="500"></div>`,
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
            });
        } else if (fail) {
            modal('Giao thất bại', `<div class="field"><label for="why">Lý do</label><select class="select" id="why">
                ${Object.entries(FAIL).map(([k, v]) => `<option value="${k}">${v}</option>`).join('')}</select></div>
                <div class="field"><label for="note">Ghi chú</label><input class="input" id="note" maxlength="500"></div>`,
            (form) => postJson(`/api/giao-hang/${encodeURIComponent(fail.dataset.fail)}/hoan-tat`, { ket_qua: 'failed', ly_do_that_bai: $('#why', form).value, ghi_chu: $('#note', form).value.trim() || null }));
        }
    });

    load();
})();
