'use strict';

/* =====================================================================
   FreshFruit - bo-catalog.js
   Luồng 1-6 (Shop Owner): danh mục, sản phẩm, bật/tắt bán, biến thể, giá, nhà cung cấp.
   ===================================================================== */

/* ---------------- Luồng 1: danh mục ---------------- */
boPages['bo-danh-muc'] = () => {
    // API: GET /api/danh-muc · POST /api/danh-muc · PATCH /api/danh-muc/{id}
    $('#boActions').innerHTML = '<button class="btn btn-primary" type="button" data-act="add">Thêm danh mục</button>';
    $('#boApp').innerHTML = `
        <div class="callout">Kéo một hàng lên hoặc xuống để đổi thứ tự hiển thị trên web (hoặc dùng nút Lên / Xuống). Danh mục còn sản phẩm không xóa được, chỉ ẩn.</div>
        <div class="toolbar">
            <div class="search"><input class="input" id="q" type="search" placeholder="Tìm tên danh mục..." aria-label="Tìm tên danh mục"></div>
            <select class="select" id="vis" aria-label="Lọc hiển thị"><option value="">Mọi trạng thái</option><option value="on">Đang hiện</option><option value="off">Đang ẩn</option></select>
            <span class="spacer"></span><span class="muted small" id="count"></span>
        </div>${boTableHtml('cats', ['Thứ tự', 'Danh mục', 'Số sản phẩm', 'Hiển thị', 'Thao tác'])}`;

    const all = () => bo.db.categories;
    const table = boTable({
        id: 'cats', cols: 5, count: '#count', unit: 'danh mục', empty: 'Chưa có danh mục nào.',
        filters: [['#q', 'q'], ['#vis', 'hien']],
        rows: () => all().filter((c) => (!boVal('#q') || boNorm(c.name).includes(boNorm(boVal('#q')))) && (!boVal('#vis') || (boVal('#vis') === 'on') === c.visible)),
        row: (c) => {
            const n = bo.catCount(c.id), i = all().indexOf(c);
            return `<tr class="drag-row" draggable="true" data-id="${c.id}">
                <td><strong>${i + 1}</strong><div class="cell-actions mt-16">
                    <button class="btn btn-ghost btn-sm" type="button" data-act="up" data-id="${c.id}" ${i === 0 ? 'disabled' : ''}>Lên</button>
                    <button class="btn btn-ghost btn-sm" type="button" data-act="down" data-id="${c.id}" ${i === all().length - 1 ? 'disabled' : ''}>Xuống</button></div></td>
                <td><strong>${esc(c.name)}</strong><div class="small muted">${esc(c.desc)}</div></td>
                <td>${n}</td>
                <td>${boBadge(c.visible ? ['Đang hiện', 'success'] : ['Đang ẩn', ''])}</td>
                <td><div class="cell-actions">
                    <button class="btn btn-outline btn-sm" type="button" data-act="edit" data-id="${c.id}">Sửa</button>
                    <button class="btn btn-outline btn-sm" type="button" data-act="toggle" data-id="${c.id}">${c.visible ? 'Ẩn' : 'Hiện'}</button></div>
                    ${n ? `<div class="small muted mt-16">Còn ${n} sản phẩm nên không xóa được, chỉ ẩn.</div>` : ''}</td></tr>`;
        }
    });

    const form = (c) => {
        const m = boModal('catModal', c ? 'Sửa danh mục' : 'Thêm danh mục', `
            ${boField('name', 'Tên danh mục', `<input class="input" id="f-name" value="${esc(c?.name)}" maxlength="100">`)}
            <div class="mt-16"></div>${boField('desc', 'Mô tả', `<textarea class="textarea" id="f-desc">${esc(c?.desc)}</textarea>`)}`,
            `${boCancelBtn}<button class="btn btn-primary" type="button" data-save>Lưu</button>`, true);
        m.querySelector('[data-save]').addEventListener('click', (e) => {
            boClear(m);
            try {
                bo.catSave(c?.id, { name: $('#f-name', m).value, desc: $('#f-desc', m).value });
                m.classList.remove('open'); toast(c ? 'Đã cập nhật danh mục' : 'Đã thêm danh mục'); table.refresh();
            } catch (err) { boFail(m, err, e.target); }
        });
    };
    const handlers = {
        add: () => form(null),
        edit: (id) => form(bo.category(id)),
        toggle: (id) => { toast(bo.catToggle(Number(id)) ? 'Đã hiện danh mục' : 'Đã ẩn danh mục'); table.refresh(); },
        up: (id) => { const i = all().findIndex((c) => c.id === Number(id)); bo.catMove(Number(id), all()[i - 1].id); table.refresh(); },
        down: (id) => { const i = all().findIndex((c) => c.id === Number(id)); bo.catMove(Number(id), all()[i + 1].id); table.refresh(); }
    };
    boOn($('#boApp'), handlers);
    boOn($('#boActions'), handlers);

    // Kéo thả đổi thứ tự
    const body = $('#cats');
    let dragId = null;
    body.addEventListener('dragstart', (e) => { const r = e.target.closest('.drag-row'); if (!r) return; dragId = Number(r.dataset.id); r.classList.add('dragging'); e.dataTransfer.effectAllowed = 'move'; });
    body.addEventListener('dragend', () => $$('.drag-row', body).forEach((r) => r.classList.remove('dragging', 'drag-over')));
    body.addEventListener('dragover', (e) => { const r = e.target.closest('.drag-row'); if (!r || dragId === null) return; e.preventDefault(); $$('.drag-over', body).forEach((x) => x.classList.remove('drag-over')); r.classList.add('drag-over'); });
    body.addEventListener('drop', (e) => {
        const r = e.target.closest('.drag-row');
        if (!r || dragId === null) return;
        e.preventDefault();
        bo.catMove(dragId, Number(r.dataset.id)); dragId = null; toast('Đã đổi thứ tự hiển thị'); table.refresh();
    });
};

/* ---------------- Luồng 2, 3: danh sách sản phẩm ---------------- */
const boThumb = (p) => bo.mainImage(p) ? `<img class="thumb-sm" src="/images/${bo.mainImage(p)}" alt="">` : '<span class="thumb-sm badge">Không ảnh</span>';

// Thông báo bật bán thất bại: nói rõ thiếu gì và đường dẫn tới chỗ bổ sung.
function boMissingError(err, productId) {
    const base = boLink('san-pham-sua', 'id=' + productId);
    const parts = err.missing.map((m) => m === 'variant'
        ? `biến thể đang bán (<a href="${base}#bien-the">thêm biến thể</a>)`
        : `loại cây (<a href="${base}#f-plantId">chọn loại cây</a>)`);
    err.html = `Chưa bật bán được: sản phẩm thiếu ${parts.join(' và ')}.`;
    return err;
}
function boToggleProduct(p, onDone, anchor) {
    if (p.status === 'on') {
        boConfirm({
            title: 'Tắt bán sản phẩm', okText: 'Tắt bán', danger: true,
            message: `Tắt bán "${esc(p.name)}"? Sản phẩm sẽ ẩn khỏi web. Các đơn đã đặt không bị ảnh hưởng.`,
            onOk: () => { bo.productSetStatus(p.id, false); toast('Đã tắt bán ' + p.name); onDone(); }
        });
        return;
    }
    try { bo.productSetStatus(p.id, true); toast('Đã bật bán ' + p.name + ', khách đã thấy sản phẩm'); onDone(); }
    catch (e) { boFail(document, e.missing ? boMissingError(e, p.id) : e, anchor); }
}

boPages['bo-san-pham'] = () => {
    // API: GET /api/san-pham · PATCH /api/san-pham/{id}/trang-thai
    $('#boActions').innerHTML = `<a class="btn btn-primary" href="${boLink('san-pham-sua')}">Thêm sản phẩm</a>`;
    $('#boApp').innerHTML = `
        <div class="toolbar">
            <div class="search"><input class="input" id="q" type="search" placeholder="Tìm tên sản phẩm..." aria-label="Tìm tên sản phẩm"></div>
            <select class="select" id="cat" aria-label="Lọc danh mục">${boOpt(bo.db.categories.map((c) => [c.id, c.name]), '', 'Mọi danh mục')}</select>
            <select class="select" id="st" aria-label="Lọc trạng thái bán"><option value="">Mọi trạng thái</option><option value="on">Đang bán</option><option value="off">Tắt bán</option></select>
            <span class="spacer"></span><span class="muted small" id="count"></span>
        </div>${boTableHtml('prods', ['Sản phẩm', 'Danh mục', 'Loại cây', 'Biến thể đang bán', 'Trạng thái bán', 'Thao tác'])}`;
    const table = boTable({
        id: 'prods', cols: 6, count: '#count', unit: 'sản phẩm', size: 5, empty: 'Không có sản phẩm phù hợp bộ lọc.',
        emptyHtml: `<a class="btn btn-primary mt-16" href="${boLink('san-pham-sua')}">Thêm sản phẩm</a>`,
        filters: [['#q', 'q'], ['#cat', 'dm'], ['#st', 'tt']],
        rows: () => bo.db.products.filter((p) => (!boVal('#q') || boNorm(p.name).includes(boNorm(boVal('#q')))) && (!boVal('#cat') || p.catId === Number(boVal('#cat'))) && (!boVal('#st') || p.status === boVal('#st'))),
        row: (p) => {
            const vs = bo.variantsOf(p.id);
            return `<tr><td><div style="display:flex;gap:10px;align-items:center">${boThumb(p)}<div><strong>${esc(p.name)}</strong>
                <div class="small muted">${p.seasons.map((s) => bo.db.seasons.find((x) => x.id === s).name).join(', ') || 'Chưa gắn mùa'}</div></div></div></td>
                <td>${esc(bo.category(p.catId).name)}</td>
                <td>${p.plantId ? esc(bo.plant(p.plantId).name) : '<span class="text-danger">Chưa gắn</span>'}</td>
                <td>${vs.filter((v) => v.active).length} / ${vs.length}</td>
                <td>${boBadge(p.status === 'on' ? ['Đang bán', 'success'] : ['Tắt bán', ''])}</td>
                <td><div class="cell-actions"><a class="btn btn-outline btn-sm" href="${boLink('san-pham-sua', 'id=' + p.id)}">Sửa</a>
                    <button class="btn ${p.status === 'on' ? 'btn-outline' : 'btn-primary'} btn-sm" type="button" data-act="toggle" data-id="${p.id}">${p.status === 'on' ? 'Tắt bán' : 'Bật bán'}</button></div></td></tr>`;
        }
    });
    boOn($('#boApp'), { toggle: (id, btn, anchor) => boToggleProduct(bo.product(id), table.refresh, anchor) });
};

/* ---------------- Luồng 2 (thêm/sửa + ảnh), 3, 4: trang sản phẩm ---------------- */
boPages['bo-san-pham-sua'] = () => {
    // API: GET/POST/PUT /api/san-pham · GET /api/loai-cay · GET /api/mua · ảnh: POST/PATCH/DELETE /api/san-pham/{id}/anh · biến thể: /api/bien-the
    const id = Number(boQuery().get('id')) || null;
    const p = id ? bo.product(id) : null;
    if (id && !p) { $('#boApp').innerHTML = '<div class="card"><div class="empty-state"><p>Không tìm thấy sản phẩm.</p></div></div>'; return; }
    $('#boActions').innerHTML = `<a class="btn btn-outline" href="${boLink('san-pham')}">Về danh sách</a>`;
    const app = $('#boApp');

    const steps = () => `<ol class="steps">
        <li class="${p ? 'done' : 'active'}">1. Thông tin</li><li class="${p ? 'active' : ''}">2. Ảnh</li><li class="${p ? 'active' : ''}">3. Biến thể và giá</li></ol>`;

    app.innerHTML = steps() + `<div class="stack">
        <div class="card"><div class="card-header"><h3>Thông tin sản phẩm</h3><div id="statusBox"></div></div>
            <form class="card-body" id="infoForm" novalidate><div class="form-grid">
                ${boField('name', 'Tên sản phẩm', `<input class="input" id="f-name" maxlength="150" value="${esc(p?.name)}">`)}
                ${boField('catId', 'Danh mục', `<select class="select" id="f-catId">${boOpt(bo.db.categories.map((c) => [c.id, c.name]), p?.catId, 'Chọn danh mục')}</select>`)}
                ${boField('plantId', 'Loại cây (bắt buộc)', `<select class="select" id="f-plantId">${boOpt(bo.db.plantTypes.map((x) => [x.id, x.name]), p?.plantId, 'Chọn loại cây')}</select>`, 'Loại cây dùng để tính hạn dùng của lô, nên bắt buộc chọn.')}
                <div class="field" data-field="seasons"><label>Mùa</label><div style="display:flex;gap:16px;flex-wrap:wrap">${bo.db.seasons.map((s) =>
                    `<label><input type="checkbox" name="season" value="${s.id}" ${p?.seasons.includes(s.id) ? 'checked' : ''}> ${s.name}</label>`).join('')}</div><small>Dùng để lọc sản phẩm theo mùa trên web.</small></div>
                ${boField('desc', 'Mô tả', `<textarea class="textarea" id="f-desc">${esc(p?.desc)}</textarea>`, '', 'full')}
            </div><div class="cell-actions mt-24"><a class="btn btn-outline" href="${boLink('san-pham')}">Hủy</a><button class="btn btn-primary" type="submit">${p ? 'Lưu thay đổi' : 'Lưu và sang bước tải ảnh'}</button></div></form></div>
        <div class="card" id="anh"><div class="card-header"><h3>Ảnh sản phẩm</h3></div><div class="card-body" id="imgBox"></div></div>
        <div class="card" id="bien-the"><div class="card-header"><h3>Biến thể</h3><button class="btn btn-primary btn-sm" type="button" data-act="addVar" id="addVarBtn">Thêm biến thể</button></div>
            <div id="varBox"></div></div></div>`;

    $('#infoForm').addEventListener('submit', (e) => {
        e.preventDefault();
        boClear(e.target);
        try {
            const saved = bo.productSave(id, {
                name: $('#f-name').value, catId: $('#f-catId').value, plantId: $('#f-plantId').value, desc: $('#f-desc').value,
                seasons: $$('[name=season]:checked').map((x) => x.value)
            });
            if (!id) { boFlash('Đã lưu sản phẩm. Tiếp theo: tải ảnh và thêm biến thể.'); location.href = boLink('san-pham-sua', 'id=' + saved.id) + '#anh'; return; }
            toast('Đã lưu thay đổi'); renderAll();
        } catch (err) { boFail(e.target, err, e.target.querySelector('[type=submit]')); }
    });

    function renderAll() { renderStatus(); renderImages(); renderVariants(); }

    function renderStatus() {
        const box = $('#statusBox');
        if (!p) { box.innerHTML = '<span class="muted small">Sản phẩm mới mặc định ở trạng thái tắt bán.</span>'; return; }
        boClear(box.parentElement);
        box.innerHTML = `${boBadge(p.status === 'on' ? ['Đang bán', 'success'] : ['Tắt bán', ''])} <button class="btn ${p.status === 'on' ? 'btn-outline' : 'btn-primary'} btn-sm" type="button" data-act="toggle">${p.status === 'on' ? 'Tắt bán' : 'Bật bán'}</button>`;
    }

    function renderImages() {
        const box = $('#imgBox');
        if (!p) { box.innerHTML = '<p class="muted">Lưu thông tin sản phẩm trước, sau đó mới tải ảnh được.</p>'; return; }
        box.innerHTML = `${p.images.length ? `<div class="image-grid">${p.images.map((i) => `
            <div class="image-tile ${i.primary ? 'primary' : ''}"><img src="/images/${i.file}" alt="${esc(i.label)}"><div class="body">
                <span class="small muted">${esc(i.label)}</span>${i.primary ? boBadge(['Ảnh đại diện', 'success']) : `<button class="btn btn-outline btn-sm" type="button" data-act="primary" data-id="${i.id}">Đặt làm ảnh đại diện</button>`}
                <button class="btn btn-ghost btn-sm text-danger" type="button" data-act="delImg" data-id="${i.id}">Xóa ảnh</button></div></div>`).join('')}</div>`
            : '<div class="empty-state">Chưa có ảnh nào. Ảnh đầu tiên được tải lên sẽ làm ảnh đại diện.</div>'}
            <div class="field mt-24" data-field="file"><label for="f-file">Thêm ảnh (JPG, PNG, WebP, tối đa 2 MB)</label>
                <div style="display:flex;gap:10px;flex-wrap:wrap"><input class="input" style="max-width:360px" id="f-file" type="file" accept="image/jpeg,image/png,image/webp"><button class="btn btn-primary" type="button" data-act="addImg">Tải ảnh lên</button></div></div>`;
    }

    function renderVariants() {
        const box = $('#varBox');
        $('#addVarBtn').style.display = p ? '' : 'none';
        if (!p) { box.innerHTML = '<div class="card-body"><p class="muted">Lưu thông tin sản phẩm trước, sau đó mới thêm biến thể được.</p></div>'; return; }
        const vs = bo.variantsOf(p.id);
        box.innerHTML = vs.length ? `<div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Quy cách</th><th>Giá bán</th><th>Tồn khả dụng</th><th>Trạng thái</th><th>Thao tác</th></tr></thead><tbody>
            ${vs.map((v) => `<tr><td><strong>${v.sku}</strong></td><td>${v.qty} ${v.unit}</td>
                <td>${v.price === null ? `<a href="${boLink('gia')}">Chưa có giá, đặt giá</a>` : money(v.price)}</td><td>${bo.skuAvailable(v.id)}</td>
                <td>${boBadge(v.active ? ['Đang bán', 'success'] : ['Đã ngừng', ''])}</td>
                <td><div class="cell-actions"><button class="btn btn-outline btn-sm" type="button" data-act="editVar" data-id="${v.id}">Sửa</button>
                    <button class="btn btn-outline btn-sm" type="button" data-act="toggleVar" data-id="${v.id}">${v.active ? 'Ngừng bán' : 'Mở bán lại'}</button></div>
                    ${bo.variantHasOrder(v) ? '<div class="small muted mt-16">Đã có đơn: chỉ ngừng bán, không xóa.</div>' : ''}</td></tr>`).join('')}</tbody></table></div>
            <div class="card-body small muted">Biến thể không có nút xóa, chỉ ngừng hoặc mở bán lại. SKU do hệ thống tự sinh.</div>`
            : '<div class="empty-state">Chưa có biến thể. Cần ít nhất một biến thể đang bán mới bật bán sản phẩm được.</div>';
    }

    function varForm(v) {
        const locked = v && bo.variantHasActivity(v);
        const m = boModal('varModal', v ? 'Sửa biến thể' : 'Thêm biến thể', `
            ${v ? boField('sku', 'SKU', `<input class="input" id="f-sku" value="${v.sku}" disabled>`, 'SKU giữ nguyên, chỉ hiển thị.') : '<p class="muted small">SKU tự sinh khi lưu, tồn ban đầu là 0.</p>'}
            <div class="form-grid mt-16">
                ${boField('qty', 'Số lượng', `<input class="input" id="f-qty" type="number" min="1" step="1" value="${v?.qty ?? ''}" ${locked ? 'disabled' : ''}>`)}
                ${boField('unit', 'Đơn vị cân', `<select class="select" id="f-unit" ${locked ? 'disabled' : ''}>${boOpt(bo.db.units.map((u) => [u.code, `${u.code} (${u.name})`]), v?.unit, 'Chọn đơn vị')}</select>`, 'Chỉ có kg và g.')}
            </div>${locked ? '<div class="callout warning mt-16">Biến thể đã có phát sinh (đơn hoặc tồn), nên khóa số lượng và đơn vị cân.</div>' : ''}`,
            `${boCancelBtn}<button class="btn btn-primary" type="button" data-save ${locked ? 'disabled' : ''}>Lưu</button>`, true);
        m.querySelector('[data-save]').addEventListener('click', (e) => {
            boClear(m);
            try {
                bo.variantSave(v?.id, { productId: p.id, qty: $('#f-qty', m).value, unit: $('#f-unit', m).value });
                m.classList.remove('open'); toast(v ? 'Đã cập nhật biến thể' : 'Đã thêm biến thể, SKU được sinh tự động'); renderAll();
            } catch (err) { boFail(m, err, e.target); }
        });
    }

    boOn(app, {
        toggle: (_, btn, anchor) => boToggleProduct(p, renderAll, anchor),
        primary: (iid) => { bo.imagePrimary(p.id, Number(iid)); toast('Đã đặt ảnh đại diện'); renderImages(); },
        delImg: (iid) => boConfirm({ title: 'Xóa ảnh', message: 'Xóa ảnh này khỏi sản phẩm? Không hoàn tác được.', okText: 'Xóa ảnh', danger: true,
            onOk: () => { bo.imageRemove(p.id, Number(iid)); toast('Đã xóa ảnh'); renderImages(); } }),
        addImg: (_, btn) => {
            const box = $('#imgBox');
            try { bo.imageAdd(p.id, $('#f-file').files[0]); toast('Đã tải ảnh lên'); renderImages(); } catch (e) { boFail(box, e, btn); }
        },
        addVar: () => varForm(null),
        editVar: (vid) => varForm(bo.variant(vid)),
        toggleVar: (vid) => { const v = bo.variant(vid); bo.variantActive(v.id, !v.active); toast(v.active ? 'Đã mở bán lại ' + v.sku : 'Đã ngừng bán ' + v.sku); renderVariants(); }
    });
    renderAll();
};

/* ---------------- Luồng 5: giá bán ---------------- */
boPages['bo-gia'] = () => {
    // API: GET /api/gia · POST /api/gia
    const variants = () => bo.db.variants;
    $('#boApp').innerHTML = `<div class="stack">
        <div class="card"><div class="card-header"><h3>Đặt hoặc đổi giá</h3></div><form class="card-body" id="priceForm" novalidate>
            <div class="form-grid">
                ${boField('variantId', 'Biến thể', `<select class="select" id="f-variantId">${boOpt(variants().map((v) => [v.id, bo.variantLabel(v)]), '', 'Chọn biến thể')}</select>`)}
                <div class="field"><span class="small muted">Giá hiện hành</span><strong id="curPrice">Chọn biến thể để xem</strong></div>
                ${boField('price', 'Giá bán mới (đ)', '<input class="input" id="f-price" type="number" min="1" step="500" inputmode="numeric">', '<span id="minHint">Giá mới chỉ áp cho giỏ hàng và đơn mới.</span>')}
            </div><div class="mt-24"><button class="btn btn-primary" type="submit">Lưu giá</button></div></form></div>
        <div><div class="toolbar"><select class="select" id="skuF" aria-label="Lọc theo SKU">${boOpt(variants().map((v) => [v.sku, v.sku]), '', 'Mọi SKU')}</select><span class="spacer"></span><span class="muted small" id="count"></span></div>
        <h3>Lịch sử đổi giá</h3>${boTableHtml('hist', ['Thời điểm', 'SKU', 'Giá cũ', 'Giá mới', 'Người đổi'])}</div></div>`;
    const hist = boTable({
        id: 'hist', cols: 5, count: '#count', unit: 'lần đổi', size: 6, empty: 'Chưa có lần đổi giá nào.', filters: [['#skuF', 'sku']],
        rows: () => bo.db.priceHistory.filter((h) => !boVal('#skuF') || h.sku === boVal('#skuF')),
        row: (h) => `<tr><td>${boDateTime(h.at)}</td><td><strong>${h.sku}</strong></td><td>${h.oldPrice === null ? '<span class="muted">Chưa có</span>' : money(h.oldPrice)}</td><td>${money(h.newPrice)}</td><td>${esc(h.by)}</td></tr>`
    });
    const sel = $('#f-variantId');
    const hint = () => {
        const v = bo.variant(sel.value);
        $('#curPrice').textContent = !v ? 'Chọn biến thể để xem' : v.price === null ? 'Chưa có giá' : money(v.price);
        if (!v) { $('#minHint').textContent = 'Giá mới chỉ áp cho giỏ hàng và đơn mới.'; return; }
        const min = bo.minPrice(v);
        $('#minHint').textContent = min === null ? 'Chưa có lô còn tồn có giá nhập, nên chưa có giá sàn. Giá mới chỉ áp cho giỏ hàng và đơn mới.' : `Giá thấp nhất được phép: ${money(min)}`;
    };
    sel.addEventListener('change', hint);
    $('#priceForm').addEventListener('submit', (e) => {
        e.preventDefault(); boClear(e.target);
        try {
            const v = bo.variant(sel.value);
            bo.priceSet(sel.value, $('#f-price').value);
            toast(`Đã đổi giá ${v.sku} thành ${money(v.price)}`); $('#f-price').value = ''; hint(); hist.refresh();
        } catch (err) { boFail(e.target, err, e.target.querySelector('[type=submit]')); }
    });
};

/* ---------------- Luồng 6: nhà cung cấp ---------------- */
boPages['bo-nha-cung-cap'] = () => {
    // API: GET /api/nha-cung-cap · POST /api/nha-cung-cap · PATCH /api/nha-cung-cap/{id}
    $('#boActions').innerHTML = '<button class="btn btn-primary" type="button" data-act="add">Thêm nhà cung cấp</button>';
    $('#boApp').innerHTML = `
        <div class="toolbar"><div class="search"><input class="input" id="q" type="search" placeholder="Tìm tên hoặc số điện thoại..." aria-label="Tìm nhà cung cấp"></div>
            <select class="select" id="st" aria-label="Lọc trạng thái"><option value="">Mọi trạng thái</option><option value="on">Đang hợp tác</option><option value="off">Đã ngừng</option></select>
            <span class="spacer"></span><span class="muted small" id="count"></span></div>
        ${boTableHtml('sups', ['Tên', 'Số điện thoại', 'Địa chỉ', 'Trạng thái', 'Thao tác'])}`;
    const table = boTable({
        id: 'sups', cols: 5, count: '#count', unit: 'nhà cung cấp', empty: 'Chưa có nhà cung cấp phù hợp.', filters: [['#q', 'q'], ['#st', 'tt']],
        rows: () => bo.db.suppliers.filter((s) => (!boVal('#q') || boNorm(s.name + s.phone).includes(boNorm(boVal('#q')))) && (!boVal('#st') || (boVal('#st') === 'on') === s.active)),
        row: (s) => `<tr><td><strong>${esc(s.name)}</strong></td><td>${s.phone}</td><td>${esc(s.address)}</td>
            <td>${boBadge(s.active ? ['Đang hợp tác', 'success'] : ['Đã ngừng', ''])}</td>
            <td><div class="cell-actions"><button class="btn btn-outline btn-sm" type="button" data-act="edit" data-id="${s.id}">Sửa</button>
            ${s.active ? `<button class="btn btn-ghost btn-sm text-danger" type="button" data-act="stop" data-id="${s.id}">Ngừng hợp tác</button>` : ''}</div></td></tr>`
    });
    const form = (s) => {
        const m = boModal('supModal', s ? 'Sửa nhà cung cấp' : 'Thêm nhà cung cấp', `
            ${boField('name', 'Tên nhà cung cấp', `<input class="input" id="f-name" value="${esc(s?.name)}">`)}<div class="mt-16"></div>
            ${boField('phone', 'Số điện thoại', `<input class="input" id="f-phone" inputmode="tel" value="${esc(s?.phone)}">`)}<div class="mt-16"></div>
            ${boField('address', 'Địa chỉ', `<input class="input" id="f-address" value="${esc(s?.address)}">`)}`,
            `${boCancelBtn}<button class="btn btn-primary" type="button" data-save>Lưu</button>`, true);
        m.querySelector('[data-save]').addEventListener('click', (e) => {
            boClear(m);
            try {
                bo.supplierSave(s?.id, { name: $('#f-name', m).value, phone: $('#f-phone', m).value, address: $('#f-address', m).value });
                m.classList.remove('open'); toast(s ? 'Đã cập nhật nhà cung cấp' : 'Đã thêm nhà cung cấp'); table.refresh();
            } catch (err) { boFail(m, err, e.target); }
        });
    };
    const handlers = {
        add: () => form(null),
        edit: (id) => form(bo.supplier(id)),
        stop: (id) => { const s = bo.supplier(id); boConfirm({ title: 'Ngừng hợp tác', okText: 'Ngừng hợp tác', danger: true,
            message: `Ngừng hợp tác với "${esc(s.name)}"? Nhà cung cấp sẽ không chọn được ở phiếu mua mới. Phiếu cũ vẫn giữ tên. Không hoàn tác được.`,
            onOk: () => { bo.supplierStop(s.id); toast('Đã ngừng hợp tác với ' + s.name); table.refresh(); } }); }
    };
    boOn($('#boApp'), handlers); boOn($('#boActions'), handlers);
};
