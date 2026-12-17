'use strict';
/* Màn khách/chủ shop dùng API khiếu nại thật; mọi thao tác ghi qua CSRF. */
(() => {
    const shop = document.body.dataset.admin === 'true';
    const base = shop ? '/api/quan-tri/khieu-nai' : '/api/khieu-nai';
    const selected = new URLSearchParams(location.search).get('id');
    const STATES = {submitted:'Chờ tiếp nhận', reviewing:'Đang xem xét', awaiting_customer:'Chờ khách bổ sung',
        compensating:'Đang bồi thường', resolved:'Đã giải quyết', rejected:'Đã từ chối', withdrawn:'Đã rút'};
    const REASONS = {damaged:'Hàng hỏng', spoiled:'Hàng thối', wrong_item:'Sai sản phẩm', missing:'Thiếu hàng', other:'Lý do khác'};
    const EVENTS = {submitted:'Gửi khiếu nại', supplement:'Khách bổ sung', response:'Phản hồi cửa hàng', withdrawn:'Khách rút khiếu nại', rejected:'Từ chối', compensation:'Bồi thường', resolved:'Đã giải quyết'};
    const OPEN = ['submitted','reviewing','awaiting_customer'];
    const time = value => value ? new Date(value).toLocaleString('vi-VN', {timeZone:'Asia/Ho_Chi_Minh'}) : '—';
    const flag = value => value === true || Number(value) === 1;
    const badge = state => `<span class="badge badge-${state === 'resolved' ? 'success' : ['withdrawn','rejected'].includes(state) ? 'danger' : 'info'}">${esc(STATES[state] || state)}</span>`;
    let rows = [];

    async function get(url) {
        const response = await fetch(url, {headers:{Accept:'application/json'}});
        if (response.redirected) throw new Error('Vui lòng đăng nhập lại để xem khiếu nại.');
        const data = response.headers.get('Content-Type')?.includes('application/json') ? await response.json() : null;
        if (!response.ok || !data) throw new Error(data?.message || 'Không tải được khiếu nại.');
        return data;
    }
    function safeUrl(value) {
        try { const url = new URL(value,location.origin); return ['https:','http:'].includes(url.protocol) ? esc(url.href) : ''; }
        catch { return ''; }
    }
    function images(photos) {
        return (photos || []).map(photo => {
            const url = safeUrl(photo);
            return url ? `<a href="${url}" target="_blank" rel="noopener noreferrer"><img class="ngoc-evidence" src="${url}" alt="Ảnh minh chứng khiếu nại" loading="lazy"></a>` : '';
        }).join('');
    }
    function failure(error) {
        $('#ngocContent').innerHTML = `<div class="card empty-state"><p role="alert">${esc(error.message || 'Không tải được dữ liệu.')}</p><button class="btn btn-outline mt-16" type="button" data-claim-retry>Thử lại</button></div>`;
    }
    function list() {
        const query = $('#claimSearch').value.trim().toLocaleLowerCase('vi');
        const state = $('#claimState').value;
        const visible = rows.filter(c => (!state || c.trang_thai === state) && `${c.id} ${c.ma_don} ${c.mo_ta} ${c.khach || ''}`.toLocaleLowerCase('vi').includes(query));
        $('#ngocStats').innerHTML = `<div class="card stat-card"><div><div class="value">${rows.length}</div><div class="label">Tổng khiếu nại</div></div></div><div class="card stat-card"><div><div class="value">${rows.filter(c => OPEN.includes(c.trang_thai)).length}</div><div class="label">Đang xem xét</div></div></div><div class="card stat-card"><div><div class="value">${rows.filter(c => c.trang_thai === 'compensating').length}</div><div class="label">Đang bồi thường</div></div></div><div class="card stat-card"><div><div class="value">${rows.filter(c => c.trang_thai === 'resolved').length}</div><div class="label">Đã giải quyết</div></div></div>`;
        const countEl = $('#claimCount');
        if (countEl) countEl.textContent = `${visible.length} / ${rows.length} khiếu nại`;
        $('#ngocContent').innerHTML = visible.length ? `<div class="card"><div class="table-wrap"><table class="data-table"><thead><tr><th>Khiếu nại / Đơn</th>${shop ? '<th>Khách hàng</th>' : ''}<th>Nội dung</th><th>Trạng thái</th><th>Ngày gửi</th><th>Thao tác</th></tr></thead><tbody>${visible.map(c => `<tr><td>#${esc(c.id)}<div class="small muted">${esc(c.ma_don)}</div></td>${shop ? `<td>${esc(c.khach)}</td>` : ''}<td>${esc(REASONS[c.ly_do] || c.ly_do)}<div class="small muted">${esc(c.mo_ta.slice(0,140))}</div></td><td>${badge(c.trang_thai)}</td><td>${esc(time(c.tao_luc))}</td><td class="cell-actions"><a class="btn btn-outline btn-sm" href="?id=${encodeURIComponent(c.id)}">Xem chi tiết</a></td></tr>`).join('')}</tbody></table></div></div>` : '<div class="card empty-state">Chưa có khiếu nại phù hợp.</div>';
    }
    function detail(data) {
        const c = data.khieu_nai;
        document.querySelector('.page-head h1').textContent = `Khiếu nại #${c.id}`;
        let actions = '';
        if (shop) {
            if (c.trang_thai === 'submitted') actions += `<button class="btn btn-primary" type="button" data-claim-action="tiep-nhan" data-id="${c.id}">Tiếp nhận</button>`;
            if (c.trang_thai === 'reviewing') actions += `<button class="btn btn-outline" type="button" data-claim-action="yeu-cau-bo-sung" data-id="${c.id}">Yêu cầu bổ sung</button>`;
            if (OPEN.includes(c.trang_thai)) actions += `<button class="btn btn-danger" type="button" data-claim-action="tu-choi" data-id="${c.id}">Từ chối</button>`;
            if ([...OPEN,'compensating'].includes(c.trang_thai) && c.thanh_toan === 'paid') actions += `<a class="btn btn-primary" href="/shop-owner/hoan-tien?khieu_nai_id=${encodeURIComponent(c.id)}">Xem phương án hoàn tiền</a>`;
        } else {
            if (c.trang_thai === 'awaiting_customer') actions += `<button class="btn btn-primary" type="button" data-claim-action="bo-sung" data-id="${c.id}">Bổ sung thông tin</button>`;
            if (OPEN.includes(c.trang_thai)) actions += `<button class="btn btn-outline" type="button" data-claim-action="rut" data-id="${c.id}">Rút khiếu nại</button>`;
        }
        const proof = c.bang_chung_hoan && safeUrl(c.bang_chung_hoan);
        $('#ngocContent').innerHTML = `<section class="card"><div class="card-body"><div class="row row-between"><h2>Đơn ${esc(c.ma_don)}</h2>${badge(c.trang_thai)}</div>${shop ? `<p>Khách hàng: ${esc(c.khach)}</p>` : ''}<p>${esc(REASONS[c.ly_do] || c.ly_do)} · ${esc(time(c.tao_luc))}</p><p class="ngoc-note">${esc(c.mo_ta)}</p><div class="row row-wrap">${images(c.anh)}</div>${c.so_tien_hoan != null ? `<p class="mt-16">Tiền hàng hoàn được duyệt: <strong>${money(c.so_tien_hoan)}</strong>${c.boi_thuong_luc ? ' · Đã xác nhận chuyển khoản' : ' · Chờ chuyển khoản'}</p>` : ''}${c.ket_qua ? `<p class="ngoc-note mt-16">Kết quả: ${esc(c.ket_qua)}</p>` : ''}${proof ? `<p><a href="${proof}" target="_blank" rel="noopener noreferrer">Xem chứng từ bồi thường</a></p>` : ''}<div class="row row-wrap mt-16">${actions}</div></div></section>
            <section class="card mt-24"><div class="card-header"><h2>Hàng bị khiếu nại</h2></div><div class="table-wrap"><table class="data-table"><thead><tr><th>Sản phẩm / Combo</th><th>SKU</th><th>Số khiếu nại / đã mua</th></tr></thead><tbody>${data.dong.map(d => `<tr><td>${esc(d.ten)}</td><td>${flag(d.la_combo) ? 'Combo' : esc(d.sku)}</td><td>${esc(d.so_luong)} / ${esc(d.da_mua)}</td></tr>`).join('')}</tbody></table></div></section>
            <section class="mt-24"><h2>Lịch sử xử lý</h2>${data.lich_su.map(e => `<article class="card mt-16"><div class="card-body"><strong>${esc(EVENTS[e.loai] || e.loai)}</strong><p class="small muted">${esc(e.nguoi_gui)} · ${esc(time(e.luc))}</p><p class="ngoc-note">${esc(e.noi_dung)}</p><div class="row row-wrap">${images(e.anh)}</div></div></article>`).join('') || '<div class="card empty-state">Chưa có lịch sử.</div>'}</section>`;
    }
    async function load() {
        $('#ngocContent').innerHTML = '<div class="card empty-state" role="status">Đang tải khiếu nại...</div>';
        try {
            if (selected !== null) {
                if (!/^[1-9]\d*$/.test(selected)) throw new Error('Mã khiếu nại không hợp lệ.');
                detail(await get(`${base}/${encodeURIComponent(selected)}`));
            } else {
                rows = await get(base);
                if (!Array.isArray(rows)) throw new Error('Danh sách khiếu nại không hợp lệ.');
                list();
            }
            return true;
        } catch (e) { failure(e); return false; }
    }

    function modal(title, body, submit) {
        $('#ngocTitle').textContent = title;
        $('#ngocBody').innerHTML = `<form id="claimForm">${body}<p id="claimError" class="notice notice-danger mt-16" role="alert" hidden></p><div class="modal-footer modal-footer-flat"><button class="btn btn-outline" type="button" data-modal-close>Hủy</button><button class="btn btn-primary" type="submit" id="claimSubmit">Xác nhận</button></div></form>`;
        $('#claimForm').addEventListener('submit',async e => {
            e.preventDefault();
            const button = $('#claimSubmit'); if (button.disabled) return;
            button.disabled = true; $('#claimError').hidden = true;
            try { await submit(); closeModalFrom(button); }
            catch (err) { $('#claimError').textContent = err.message || 'Không thực hiện được thao tác.'; $('#claimError').hidden = false; }
            finally { button.disabled = false; }
        });
        openModal('ngocModal');
    }
    const noteField = label => `<div class="field mt-16"><label for="claimNote">${label}</label><textarea class="textarea" id="claimNote" maxlength="2000" required></textarea></div>`;
    const photoField = '<div class="field mt-16"><label for="claimPhotos">Ảnh minh chứng (tối đa 5 ảnh, 5 MB/ảnh)</label><input class="input" id="claimPhotos" type="file" accept="image/jpeg,image/png,image/webp" multiple></div>';
    function note() {
        const value = $('#claimNote').value.trim();
        if (!value || value.length > 2000) throw new Error('Nhập mô tả từ 1 đến 2000 ký tự.');
        return value;
    }
    function selectedFiles() {
        const files = Array.from($('#claimPhotos').files);
        if (files.length > 5 || files.some(f => !['image/jpeg','image/png','image/webp'].includes(f.type) || !f.size || f.size > 5 * 1024 * 1024)) throw new Error('Chỉ chọn tối đa 5 ảnh JPG/PNG/WEBP, mỗi ảnh không vượt 5 MB.');
        return files;
    }
    async function upload(files) {
        const results = [];
        for (const file of files) {
            const body = new FormData(); body.append('file',file);
            const token = document.querySelector('meta[name="_csrf"]')?.content;
            const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            const r = await fetch('/api/khieu-nai/anh',{method:'POST',headers:token ? {[header]:token} : {},body});
            if (r.redirected) throw new Error('Phiên đăng nhập đã thay đổi, vui lòng đăng nhập lại.');
            const data = r.headers.get('Content-Type')?.includes('application/json') ? await r.json() : null;
            if (!r.ok || !data?.url) throw new Error(data?.message || 'Không tải được ảnh minh chứng.');
            results.push(data.url);
        }
        return results;
    }
    async function create(trigger) {
        trigger.disabled = true;
        try {
            const eligible = await get('/api/khieu-nai/du-dieu-kien');
            if (!eligible.don_hang.length) throw new Error('Chưa có đơn còn trong thời hạn và có dòng hàng đủ điều kiện khiếu nại.');
            const requestedOrder = new URLSearchParams(location.search).get('don_id');
            let order = requestedOrder ? eligible.don_hang.find(o => String(o.don_id) === requestedOrder) : eligible.don_hang[0];
            if (!order) throw new Error('Đơn được chọn không còn trong thời hạn hoặc không còn dòng đủ điều kiện khiếu nại.');
            modal('Tạo khiếu nại',`<div class="field"><label for="claimOrder">Đơn hàng</label><select class="select" id="claimOrder" required>${eligible.don_hang.map(o => `<option value="${o.don_id}">${esc(o.ma_don)}</option>`).join('')}</select></div><p class="small muted mt-16" id="claimDeadline"></p><div id="claimItems"></div><div class="field mt-16"><label for="claimReason">Lý do</label><select class="select" id="claimReason" required>${eligible.ly_do.map(r => `<option value="${esc(r.ma)}">${esc(REASONS[r.ma] || r.ten)}</option>`).join('')}</select></div>${noteField('Mô tả vấn đề')}${photoField}<p class="small muted mt-16">Hàng hỏng/thối bắt buộc có ảnh. Dòng đang có khiếu nại hoặc đã được bồi thường không thể gửi thêm.</p>`,async () => {
                const description = note(), files = selectedFiles();
                const reason = $('#claimReason').value;
                const dong = order.dong.flatMap((d,i) => $('#claimCheck'+i).checked ? [{dong_don_id:d.dong_don_id,so_luong:Number($('#claimQty'+i).value)}] : []);
                if (!dong.length) throw new Error('Chọn ít nhất một dòng hàng.');
                for (const d of dong) {
                    const original = order.dong.find(item => item.dong_don_id === d.dong_don_id);
                    if (!Number.isInteger(d.so_luong) || d.so_luong < 1 || d.so_luong > Number(original.da_mua) || flag(original.da_khieu_nai)) throw new Error('Số lượng vượt số đã mua hoặc dòng đã có khiếu nại.');
                }
                if (['damaged','spoiled'].includes(reason) && !files.length) throw new Error('Hàng hỏng hoặc thối cần ảnh minh chứng.');
                const response = await postJson(base,{don_id:order.don_id,ly_do:reason,mo_ta:description,dong,anh:await upload(files)});
                if (!response?.id) throw new Error('Chưa nhận được xác nhận tạo khiếu nại.');
                toast('Đã gửi khiếu nại đến cửa hàng.'); location.href = `${location.pathname}?id=${encodeURIComponent(response.id)}`;
            });
            function items() {
                $('#claimDeadline').textContent = `Hạn gửi (giờ Việt Nam): ${time(order.han_khieu_nai)} · ${order.so_gio} giờ kể từ khi giao.`;
                $('#claimItems').innerHTML = `<div class="table-wrap"><table class="data-table"><thead><tr><th>Chọn</th><th>Hàng đã mua</th><th>Đã mua</th><th>Số khiếu nại</th></tr></thead><tbody>${order.dong.map((d,i) => `<tr><td><input id="claimCheck${i}" data-claim-line="${i}" type="checkbox" aria-label="Chọn ${esc(d.ten)}" ${flag(d.da_khieu_nai) ? 'disabled' : ''}></td><td>${esc(d.ten)}${flag(d.da_khieu_nai) ? '<div class="small muted">Đã có khiếu nại</div>' : ''}</td><td>${esc(d.da_mua)}</td><td><input class="input cell-input" type="number" id="claimQty${i}" min="1" max="${Number(d.da_mua)}" step="1" value="1" required disabled aria-label="Số khiếu nại ${esc(d.ten)}"></td></tr>`).join('')}</tbody></table></div>`;
            }
            $('#claimOrder').addEventListener('change',() => { order = eligible.don_hang.find(o => String(o.don_id) === $('#claimOrder').value) || eligible.don_hang[0]; items(); });
            $('#claimOrder').value = String(order.don_id);
            items();
        } catch (e) { toast(e.message,'error'); }
        finally { trigger.disabled = false; }
    }

    document.addEventListener('change',e => {
        const checkbox = e.target.closest('[data-claim-line]');
        if (checkbox) $('#claimQty'+checkbox.dataset.claimLine).disabled = !checkbox.checked;
    });
    document.addEventListener('click',async e => {
        if (e.target.closest('[data-claim-retry]')) { await load(); return; }
        const start = e.target.closest('[data-claim-create]');
        if (start && !start.disabled) { await create(start); return; }
        const button = e.target.closest('[data-claim-action]');
        if (!button || button.disabled) return;
        const action = button.dataset.claimAction, id = button.dataset.id;
        if (action === 'tiep-nhan') {
            button.disabled = true;
            try { await postJson(`${base}/${id}/${action}`); toast('Đã tiếp nhận khiếu nại.'); await load(); }
            catch (err) { toast(err.message,'error'); } finally { button.disabled = false; }
            return;
        }
        const titles = {'rut':'Rút khiếu nại','bo-sung':'Bổ sung thông tin','yeu-cau-bo-sung':'Yêu cầu khách bổ sung','tu-choi':'Từ chối khiếu nại'};
        modal(titles[action] || 'Xử lý khiếu nại',action === 'rut' ? '<p>Bạn xác nhận rút khiếu nại này?</p>' : noteField(action === 'tu-choi' ? 'Lý do từ chối' : 'Nội dung') + (action === 'bo-sung' ? photoField : ''),async () => {
            const body = action === 'rut' ? undefined : {mo_ta:note(),anh:action === 'bo-sung' ? await upload(selectedFiles()) : []};
            const response = await postJson(`${base}/${encodeURIComponent(id)}/${action}`,body);
            if (!response?.ok) throw new Error('Chưa nhận được xác nhận từ hệ thống.');
            toast('Đã cập nhật khiếu nại.'); await load();
        });
    });
    if (selected !== null) {
        $('#ngocToolbar').hidden = true; $('#ngocStats').hidden = true;
        $('#ngocActions').innerHTML = `<a class="btn btn-outline" href="${esc(location.pathname)}">Quay lại danh sách</a>`;
    } else {
        $('#ngocActions').innerHTML = shop ? '' : '<button class="btn btn-primary" type="button" data-claim-create>Tạo khiếu nại</button>';
        $('#ngocToolbar').innerHTML = `<div class="search"><input class="input" type="search" id="claimSearch" aria-label="Tìm khiếu nại" placeholder="Tìm mã đơn hoặc nội dung..."></div><select class="select" id="claimState" aria-label="Lọc trạng thái"><option value="">Mọi trạng thái</option>${Object.entries(STATES).map(([key,label]) => `<option value="${key}">${label}</option>`).join('')}</select><span class="spacer"></span><span class="muted small" id="claimCount"></span>`;
        $('#claimSearch').addEventListener('input',list); $('#claimState').addEventListener('change',list);
    }
    load().then(async loaded => {
        if (loaded && !shop && selected === null && new URLSearchParams(location.search).has('don_id')) {
            const trigger = $('[data-claim-create]');
            if (trigger) await create(trigger);
        }
    });
})();
