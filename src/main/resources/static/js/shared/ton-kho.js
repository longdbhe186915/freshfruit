'use strict';
/*
 // * Màn tồn kho (shop-owner và staff dùng chung một bố cục).
 // * GET /api/quan-tri/bien-the, /lo, /san-pham, /ton-kho, /ton-kho/san-pham -> thanh lọc + danh sách sản phẩm (biến thể + các lô, mỗi lô một dòng tính bằng kg).
 // * Chủ shop đặt ngưỡng cảnh báo tồn thấp của từng sản phẩm. Nhân viên bấm nút ở dòng lô -> form một phiếu -> POST /api/quan-tri/phieu-kho -> tải lại danh sách.
 * Không có nút đóng gói: gói được đóng tự động khi khách đặt đơn (OrderService.reserve), dòng tồn theo biến thể chỉ xuất hiện sau đó.
 * Quyền thật kiểm ở backend (SecurityConfig: POST /phieu-kho chỉ staff).
 */
(() => {
    // icon: chèn biểu tượng SVG; has: so từ khóa tìm kiếm.
    const icon = (name) => `<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><use href="/images/ui/admin-icons.svg#${name}"></use></svg>`;
    const has = (text, v) => khopTuKhoa(text, v);

    // Khối lượng dễ đọc: dưới 1 kg hiện bằng gam để chủ shop không phải đọc số thập phân dài.
    const weight = (kg) => (Number(kg) < 1 ? `${BO.num(Number(kg) * 1000)} g` : BO.kg(kg));
    // Trạng thái giữ lại khi tải lại: hàng đang mở (expandedIds), tab đang chọn, chiều sắp xếp.
    // Tải (hoặc tải lại) toàn màn: xóa phần cũ trước, BO.view lo trạng thái đang tải và lỗi.
    let total = new Map(), stockRows = [], loadProducts = () => {};
    // lotKg nhớ mã lô và kg thực tế của từng lô, để hộp thoại "Điều chỉnh" dùng lại mà không gọi BE.
    const lotKg = new Map();
    const expandedIds = new Set();
    let activeTab = '';
    let sortAvail = '';

    // Gắn class để CSS của màn tồn kho chỉ áp dụng cho trang này.
    BO.app.closest?.('.admin-content')?.classList?.add('stock-admin-page');
    if (BO.actions) {
        // Nút đầu trang: "Tải lại" (xử lý ở phần sự kiện bên dưới) và "+ Nhập hàng" (link sang màn nhập hàng, không gọi API).
        BO.actions.innerHTML = `<button class="btn btn-outline" type="button" data-stock-reload>${icon('refresh')}Tải lại</button>
            <a class="btn btn-primary" href="/${BO.owner ? 'shop-owner' : 'staff'}/nhap-hang">+ Nhập hàng</a>`;
    }

    // Chủ shop và nhân viên cùng một bố cục: KPI tổng quan, tab trạng thái, bảng sản phẩm kèm hàng con mở rộng theo từng lô.
    BO.app.innerHTML = `<div class="stat-grid" data-stats></div>
        <div class="stock-tabs" role="tablist" aria-label="Nhóm tồn kho" data-tabs></div>
        <div class="card stock-panel">
            <div class="toolbar" data-filters>
                <div class="stock-search">${icon('search')}${BO.search('q', 'Tìm theo tên sản phẩm, SKU hoặc mã lô')}</div>
                ${BO.filter('ton', 'Mọi mức tồn', [['thap', 'Tồn thấp'], ['chua_dat', 'Chưa đặt ngưỡng'], ['het', 'Hết hàng']])}
                ${BO.filter('han', 'Mọi hạn sử dụng', [['sap_het_han', 'Có lô sắp hết hạn'], ['can_huy', 'Có lô cần hủy'], ['bi_khoa', 'Có lô đã khóa']])}
                ${BO.filter('nguon', 'Mọi nguồn hàng', [['thu_hoach', 'Tự trồng'], ['mua_ngoai', 'Nhập ngoài']])}
                <select class="select" name="danh_muc" aria-label="Lọc theo danh mục"><option value="">Mọi danh mục</option></select>
                <select class="select" name="sap_xep" aria-label="Sắp xếp theo khả dụng">
                    <option value="">Sắp xếp: Tên A–Z</option>
                    <option value="asc">Khả dụng: Thấp → Cao</option>
                    <option value="desc">Khả dụng: Cao → Thấp</option>
                </select>
                <span class="spacer"></span>
                <button class="btn btn-outline btn-sm" type="button" data-toggle-all hidden>Mở rộng tất cả</button>
                <span class="muted small" data-count></span>
            </div>
            <div data-by-product aria-live="polite"></div>
        </div>`;
    // Lấy sẵn các vùng trên trang để vẽ và gắn sự kiện; byId tra sản phẩm theo id khi lọc, sắp xếp.
    const statsHost = $('[data-stats]', BO.app);
    const tabsHost = $('[data-tabs]', BO.app);
    const filters = $('[data-filters]', BO.app);
    const productHost = $('[data-by-product]', BO.app);
    const toggleAllBtn = $('[data-toggle-all]', filters);
    const catSelect = $('[name="danh_muc"]', filters);
    const sortSelect = $('[name="sap_xep"]', filters);
    let byId = new Map();

    // Số ngày còn lại tính theo ngày Việt Nam, không theo múi giờ máy người dùng. Số âm là đã quá hạn.
    const vnTodayMs = () => Date.parse(`${BO.today()}T00:00:00+07:00`);
    const daysLeft = (ymd) => ymd ? Math.round((Date.parse(`${String(ymd).slice(0, 10)}T00:00:00+07:00`) - vnTodayMs()) / 86400000) : null;

    // Cột "Hạn sử dụng" của sản phẩm, xét theo thứ tự ưu tiên: chưa có lô, mọi lô đã khóa, có lô cần hủy, rồi số ngày của lô chưa khóa hết hạn sớm nhất.
    function expirySummary(p) {
        if (!p.lots.length) return '<span class="muted">Chưa có lô</span>';
        const sortedLots = [...p.lots].sort((a, b) => a.han_dung.localeCompare(b.han_dung) || a.id - b.id);
        const active = sortedLots.find((l) => !l.bi_khoa) || sortedLots[0];
        if (sortedLots.every((l) => l.bi_khoa)) return '<span class="text-danger">Đã khóa</span>';
        if (sortedLots.some((l) => l.can_huy)) return '<span class="text-danger">Cần hủy / hết hạn</span>';
        const days = daysLeft(active.han_dung);
        if (days != null && days < 0) return '<span class="text-danger">Đã hết hạn</span>';
        if (days === 0) return '<span class="text-danger">Hết hạn hôm nay</span>';
        if (active.sap_het_han || (days != null && days <= 7)) return `<span class="stock-exp-warn">Còn ${days} ngày</span>`;
        if (days != null && days <= 30) return `Còn ${days} ngày`;
        return 'Ổn định';
    }

    // 4 thẻ tổng quan, tính từ dữ liệu đã tải. "Lô cần chú ý" = sắp hết hạn, cần hủy hoặc đã khóa.
    function renderStats(sorted, lots) {
        const totalKg = sorted.reduce((acc, p) => acc + Number(total.get(p.id)?.tong_kg ?? 0), 0);
        const activeProducts = sorted.filter((p) => Number(total.get(p.id)?.tong_kg ?? 0) > 0).length;
        const lowCount = sorted.filter((p) => !!total.get(p.id)?.ton_thap).length;
        const safeCount = Math.max(0, sorted.length - lowCount);
        const expiringLots = lots.filter((l) => !!l.sap_het_han && !l.bi_khoa).length;
        const lockedLots = lots.filter((l) => !!l.bi_khoa).length;
        const attentionLots = lots.filter((l) => !!l.sap_het_han || !!l.can_huy || !!l.bi_khoa).length;

        // Mỗi thẻ: màu, biểu tượng, con số, nhãn, dòng phụ.
        const cards = [
            ['is-blue', 'box', sorted.length, 'Tổng sản phẩm', `${lots.length} lô trong kho · ${sorted.length} mặt hàng`],
            ['is-green', 'warehouse', weight(totalKg), 'Tổng tồn kho', `${activeProducts} sản phẩm còn hàng`],
            ['is-amber', 'clipboard', lowCount, 'Cảnh báo tồn thấp', `${safeCount} sản phẩm an toàn`],
            ['is-danger', 'message', attentionLots, 'Lô cần chú ý', `${expiringLots} sắp hết hạn · ${lockedLots} đã khóa`]
        ];
        statsHost.innerHTML = cards.map(([tone, code, val, label, sub]) => `<div class="card stat-card stock-stat ${tone}">
            <div class="stock-stat-body">
                <div class="value">${esc(val)}</div>
                <div class="label">${esc(label)}</div>
                <div class="stock-stat-sub">${esc(sub)}</div>
            </div>
            <span class="stock-stat-chip" aria-hidden="true">${icon(code)}</span>
        </div>`).join('');
    }

    // Số trong ngoặc ở mỗi tab là số sản phẩm (không phải số lô) thỏa điều kiện.
    function renderTabs(sorted) {
        const lowN = sorted.filter((p) => !!total.get(p.id)?.ton_thap).length;
        const outN = sorted.filter((p) => Number(total.get(p.id)?.tong_kg ?? 0) <= 0).length;
        const expN = sorted.filter((p) => p.lots.some((l) => !!l.sap_het_han)).length;
        const lockN = sorted.filter((p) => p.lots.some((l) => !!l.bi_khoa)).length;
        // Mỗi tab gồm khóa lọc và nhãn hiển thị; khóa rỗng là "Tất cả".
        const defs = [
            ['', `Tất cả (${sorted.length})`],
            ['thap', `Tồn kho thấp (${lowN})`],
            ['het', `Hết hàng (${outN})`],
            ['sap_het_han', `Sắp hết hạn (${expN})`],
            ['bi_khoa', `Đã khóa (${lockN})`]
        ];
        tabsHost.innerHTML = defs.map(([key, text]) => `<button type="button" class="${key === activeTab ? 'active' : ''}" data-stock-tab="${key}" aria-selected="${key === activeTab}">${text}</button>`).join('');
    }

    // Nhãn nút đổi thành "Thu gọn tất cả" khi mọi hàng đang hiện đều đã mở.
    function syncToggleAllLabel() {
        const rows = $$('tr[data-product]', productHost).filter((r) => !r.hidden);
        toggleAllBtn.hidden = !rows.length;
        const allOpen = rows.length > 0 && rows.every((r) => expandedIds.has(r.dataset.product));
        toggleAllBtn.textContent = allOpen ? 'Thu gọn tất cả' : 'Mở rộng tất cả';
    }

    // Mở hoặc đóng hàng con (danh sách lô); hàng cha đang bị lọc ẩn thì hàng con cũng ẩn.
    function setExpanded(id, open) {
        if (open) expandedIds.add(id);
        else expandedIds.delete(id);
        const row = $(`tr[data-product="${CSS.escape(id)}"]`, productHost);
        const sub = $(`tr[data-subrow="${CSS.escape(id)}"]`, productHost);
        const btn = row ? $(`[data-expand="${CSS.escape(id)}"]`, row) : null;
        if (sub) sub.hidden = !open || Boolean(row?.hidden);
        row?.classList.toggle('is-open', open);
        btn?.setAttribute('aria-expanded', String(open));
    }

    // Tab "thấp" và "hết" xét tổng kg của sản phẩm; tab còn lại chỉ cần một lô có cờ tương ứng.
    const matchTab = (p, t) => !activeTab
        || (activeTab === 'thap' ? !!t.ton_thap
        : activeTab === 'het' ? Number(t.tong_kg ?? 0) <= 0
        : p.lots.some((l) => !!l[activeTab]));

    // Một sản phẩm chỉ hiện khi đạt TẤT CẢ: tab, từ khóa (tên, SKU hoặc mã lô), mức tồn, hạn, nguồn, danh mục.
    const applyFilters = () => {
        const value = (name) => $(`[name="${name}"]`, filters).value;
        const q = value('q'), ton = value('ton'), han = value('han'), nguon = value('nguon'), dm = value('danh_muc');
        let shown = 0;
        $$('tr[data-product]', productHost).forEach((row) => {
            const id = row.dataset.product;
            const p = byId.get(id), t = total.get(p.id) ?? {};
            const ok = matchTab(p, t)
                && (!q || has(p.name, q) || p.variants.some((v) => has(v.sku, q)) || p.lots.some((l) => has(l.ma_lo, q)))
                && (!ton || (ton === 'thap' ? !!t.ton_thap : ton === 'chua_dat' ? t.nguong_kg == null : Number(t.tong_kg ?? 0) <= 0))
                && (!han || p.lots.some((l) => !!l[han]))
                && (!nguon || p.lots.some((l) => l.nguon === nguon))
                && (!dm || p.category === dm);
            row.hidden = !ok;
            const sub = $(`tr[data-subrow="${CSS.escape(id)}"]`, productHost);
            if (sub) sub.hidden = !ok || !expandedIds.has(id);
            if (ok) shown += 1;
        });
        $('[data-count]', filters).textContent = `Hiển thị ${shown} sản phẩm`;
        $('[data-empty]', productHost)?.toggleAttribute('hidden', shown > 0);
        syncToggleAllLabel();
    };

    // Giữ ô chọn sắp xếp và mũi tên ở cột "Khả dụng" khớp nhau.
    const syncSortUi = () => {
        if (sortSelect) sortSelect.value = sortAvail;
        const btn = $('[data-sort-avail]', productHost);
        const ico = $('[data-sort-icon]', productHost);
        if (btn) {
            btn.classList.toggle('is-active', Boolean(sortAvail));
            btn.setAttribute('aria-label', sortAvail === 'asc'
                ? 'Đang sắp xếp khả dụng từ thấp đến cao'
                : sortAvail === 'desc' ? 'Đang sắp xếp khả dụng từ cao đến thấp' : 'Sắp xếp theo khả dụng');
        }
        if (ico) ico.textContent = sortAvail === 'asc' ? '↑' : sortAvail === 'desc' ? '↓' : '↕';
        const th = btn?.closest('th');
        if (th) th.setAttribute('aria-sort', sortAvail === 'asc' ? 'ascending' : sortAvail === 'desc' ? 'descending' : 'none');
    };

    // Sắp xếp bằng cách dời các hàng có sẵn, hàng con luôn đi theo hàng cha; khả dụng bằng nhau thì theo tên.
    const applySort = () => {
        const tbody = $('.stock-main-table tbody', productHost);
        if (!tbody) return;
        const pairs = $$('tr[data-product]', tbody).map((row) => ({
            p: byId.get(row.dataset.product),
            row,
            sub: $(`tr[data-subrow="${CSS.escape(row.dataset.product)}"]`, tbody)
        }));
        pairs.sort((a, b) => {
            if (sortAvail === 'asc') return (a.p.avail - b.p.avail) || a.p.name.localeCompare(b.p.name, 'vi');
            if (sortAvail === 'desc') return (b.p.avail - a.p.avail) || a.p.name.localeCompare(b.p.name, 'vi');
            return a.p.name.localeCompare(b.p.name, 'vi');
        });
        pairs.forEach(({ row, sub }) => {
            tbody.appendChild(row);
            if (sub) tbody.appendChild(sub);
        });
        syncSortUi();
    };

    // Ô tìm kiếm và các ô lọc, sắp xếp: chỉ lọc trên dữ liệu đã tải, không gọi BE.
    filters.addEventListener('input', applyFilters);
    // Đổi ô sắp xếp thì chỉ sắp xếp lại; đổi ô lọc khác thì lọc lại.
    filters.addEventListener('change', (e) => {
        if (e.target === sortSelect) {
            sortAvail = sortSelect.value;
            applySort();
            return;
        }
        applyFilters();
    });
    // Tab trạng thái (Tất cả, Tồn thấp, Hết hàng, Sắp hết hạn, Đã khóa): lọc ở JS, không gọi BE.
    tabsHost.addEventListener('click', (e) => {
        const tab = e.target.closest('[data-stock-tab]');
        if (!tab) return;
        activeTab = tab.dataset.stockTab;
        $$('[data-stock-tab]', tabsHost).forEach((b) => {
            const active = b.dataset.stockTab === activeTab;
            b.classList.toggle('active', active);
            b.setAttribute('aria-selected', String(active));
        });
        applyFilters();
    });
    // Mở rộng tất cả / Thu gọn tất cả: chỉ chạy ở JS, không gọi BE.
    toggleAllBtn.addEventListener('click', () => {
        const visibleIds = $$('tr[data-product]', productHost).filter((r) => !r.hidden).map((r) => r.dataset.product);
        const openNext = !visibleIds.every((id) => expandedIds.has(id));
        visibleIds.forEach((id) => setExpanded(id, openNext));
        syncToggleAllLabel();
    });
    // Khả dụng ↕ (sắp xếp), mũi tên và click vào hàng (mở danh sách lô): chỉ chạy ở JS, không gọi BE.
    productHost.addEventListener('click', (e) => {
        const sortBtn = e.target.closest('[data-sort-avail]');
        if (sortBtn) {
            // Bấm cột "Khả dụng" xoay vòng: tăng dần, giảm dần, rồi về theo tên.
            sortAvail = sortAvail === 'asc' ? 'desc' : sortAvail === 'desc' ? '' : 'asc';
            applySort();
            return;
        }
        const exp = e.target.closest('[data-expand]');
        if (exp) {
            const id = exp.dataset.expand;
            setExpanded(id, !expandedIds.has(id));
            syncToggleAllLabel();
            return;
        }
        // Bấm vào link hoặc nút trong hàng thì không mở hàng.
        if (e.target.closest('a,button,input,select')) return;
        const mainRow = e.target.closest('tr[data-product]');
        if (mainRow) {
            const id = mainRow.dataset.product;
            setExpanded(id, !expandedIds.has(id));
            syncToggleAllLabel();
        }
    });
    // Tải lại: GET …/bien-the, …/lo, …/san-pham, …/ton-kho, …/ton-kho/san-pham (5 API song song)
    //   -> Variant, Batch, Product, InventoryController. Xong: vẽ lại toàn màn.
    BO.actions?.addEventListener('click', (e) => {
        if (e.target.closest('[data-stock-reload]')) loadProducts();
    });

    loadProducts = () => {
        statsHost.innerHTML = '';
        tabsHost.innerHTML = '';
        toggleAllBtn.hidden = true;
        // LẤY DỮ LIỆU: gọi 5 API cùng lúc, đủ cả 5 mới vẽ (Promise.all).
        //   /bien-the         -> ProductVariantController: biến thể, SKU
        //   /lo               -> BatchController: lô, ngày, hạn dùng, giá nhập, kg thô còn lại (kg_con)
        //   /san-pham         -> ProductController: ảnh, danh mục
        //   /ton-kho          -> InventoryController: số gói thực tế và đang giữ theo lô, SKU
        //   /ton-kho/san-pham -> InventoryController: tổng kg, ngưỡng, cờ tồn thấp
        return BO.view(productHost, () => Promise.all([BO.get('/api/quan-tri/bien-the'), BO.get('/api/quan-tri/lo'), BO.get('/api/quan-tri/san-pham'), BO.get('/api/quan-tri/ton-kho'), BO.get('/api/quan-tri/ton-kho/san-pham')]), ([variants, lots, catalog, stock, totals]) => {
            // Ghép 5 kết quả thành danh sách sản phẩm. Sản phẩm chỉ xuất hiện khi có biến thể hoặc có lô; /san-pham chỉ bổ sung ảnh và danh mục.
            const products = new Map();
            const images = new Map(catalog.map((c) => [c.id, c.anh_dai_dien]));
            const categories = new Map(catalog.map((c) => [c.id, c.ten_danh_muc || '']));
            total = new Map(totals.map((t) => [t.product_id, t]));
            const of = (id, name) => {
                if (!products.has(id)) products.set(id, { id, name, category: categories.get(id) || '', variants: [], lots: [] });
                return products.get(id);
            };
            variants.forEach((v) => of(v.san_pham_id, v.ten_san_pham).variants.push(v));
            lots.forEach((l) => {
                if (l.anh_dai_dien) images.set(l.product_id, l.anh_dai_dien);
                of(l.product_id, l.ten_san_pham).lots.push(l);
            });
            stockRows = stock;
            // Gom các dòng tồn theo lô, vì một lô có thể đóng gói thành nhiều SKU.
            const stockOf = new Map();
            stock.forEach((s) => stockOf.set(s.lo_id, [...(stockOf.get(s.lo_id) || []), s]));

            // Dựng lại ô lọc danh mục từ dữ liệu mới, giữ lựa chọn cũ nếu còn.
            const prevCat = catSelect.value;
            const catNames = [...new Set([...products.values()].map((p) => p.category).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'vi'));
            catSelect.innerHTML = '<option value="">Mọi danh mục</option>' + catNames.map((c) => `<option value="${esc(c)}">${esc(c)}</option>`).join('');
            if (catNames.includes(prevCat)) catSelect.value = prevCat;

            // Số của mỗi lô tính ở đây: thực tế = kg thô + số gói × kg mỗi gói; còn bán được = thực tế - đang giữ.
            const lotMetrics = (l) => {
                const rows = stockOf.get(l.id) || [];
                const sum = (f) => rows.reduce((kg, s) => kg + f(s) * Number(s.kg_moi_goi), 0);
                const onHand = Number(l.kg_con) + sum((s) => s.thuc_te);
                const held = sum((s) => s.dang_giu);
                return { onHand, held, sellable: onHand - held };
            };
            // Nhãn trạng thái lô: "Đã khóa" ưu tiên hơn "Sắp hết hạn"; "Tạm dừng bán" hiện thêm độc lập.
            const state = (l) => [l.bi_khoa ? BO.badge('Đã khóa', 'danger') : l.sap_het_han ? BO.badge('Sắp hết hạn', 'warning') : '', l.tam_dung ? BO.badge('Tạm dừng bán', 'warning') : ''].join(' ');
            // Dòng lô. Nút "Điều chỉnh" chỉ nhân viên thấy.
            const lotRows = (l) => {
                const { onHand, held, sellable } = lotMetrics(l);
                lotKg.set(l.id, { ma: l.ma_lo, onHand });
                return `<tr>
                    <td><a class="stock-lot-link" href="/${BO.owner ? 'shop-owner' : 'staff'}/lo?id=${esc(l.id)}">${esc(l.ma_lo)}</a>${stockTrace(l)}</td>
                    <td>${BO.date(l.ngay_thu_hoach)}</td>
                    <td>${BO.date(l.han_dung)} ${state(l)}</td>
                    <td class="num-col">${l.gia_nhap_kg == null ? '—' : money(l.gia_nhap_kg)}</td>
                    <td class="num-col">${weight(l.kg_dat)}</td>
                    <td class="num-col">${weight(l.kg_da_ban)}</td>
                    <td class="num-col">${weight(onHand)}</td>
                    <td class="num-col">${weight(held)}</td>
                    <td class="num-col"><strong class="${sellable <= 0 ? 'text-danger' : 'text-success'}">${weight(sellable)}</strong></td>
                    ${BO.owner ? '' : `<td class="cell-actions">${BO.button('adjust', 'Điều chỉnh', l.id)}</td>`}
                </tr>`;
            };

            // Sắp theo tên trước, rồi vẽ thẻ tổng quan và tab.
            const sorted = [...products.values()].sort((a, b) => a.name.localeCompare(b, 'vi'));
            byId = new Map(sorted.map((p) => [String(p.id), p]));
            renderStats(sorted, lots);
            renderTabs(sorted);

            // Mỗi sản phẩm vẽ 2 hàng: hàng tóm tắt và hàng con (ẩn cho đến khi mở).
            const bodyHtml = sorted.map((p) => {
                const t = total.get(p.id) ?? {};
                const img = images.get(p.id);
                const letter = esc((p.name || '?').trim().charAt(0).toUpperCase());
                // Số ở dòng sản phẩm = cộng các lô. Sản phẩm chưa có lô thì lấy tổng kg từ /ton-kho/san-pham.
                const totalsAgg = p.lots.reduce((acc, l) => {
                    const m = lotMetrics(l);
                    acc.onHand += m.onHand;
                    acc.held += m.held;
                    acc.sellable += m.sellable;
                    return acc;
                }, { onHand: 0, held: 0, sellable: 0 });
                const onHand = p.lots.length ? totalsAgg.onHand : Number(t.tong_kg ?? 0);
                const held = totalsAgg.held;
                const avail = p.lots.length ? totalsAgg.sellable : Number(t.tong_kg ?? 0);
                p.avail = avail;
                const skus = p.variants.slice(0, 2).map((v) => v.sku).filter(Boolean).join(', ') + (p.variants.length > 2 ? ` +${p.variants.length - 2}` : '');
                const subLine = [skus, p.category].filter(Boolean).join(' · ') || 'Chưa có biến thể';
                // Trạng thái xét TỔNG KG trong kho so với ngưỡng, không xét số khả dụng: hàng bị giữ hết vẫn có thể ghi "Đủ hàng".
                const statusBadge = Number(t.tong_kg ?? 0) <= 0
                    ? BO.badge('Hết hàng', 'danger')
                    : t.ton_thap ? BO.badge('Tồn thấp', 'warning') : BO.badge('Đủ hàng', 'success');
                const isOpen = expandedIds.has(String(p.id));

                // Dòng sản phẩm: "Chi tiết" là link sang trang khác, nút mũi tên mở danh sách lô.
                const mainRow = `<tr class="stock-main-row${isOpen ? ' is-open' : ''}" data-product="${esc(p.id)}">
                    <td><div class="stock-product-cell">
                        <span class="stock-thumb" aria-hidden="true">${letter}${img ? `<img src="${esc(img)}" alt="">` : ''}</span>
                        <div class="stock-product-title">
                            <strong>${esc(p.name)}</strong>
                            <span class="muted small">${esc(subLine)}</span>
                        </div>
                    </div></td>
                    <td class="small muted">${p.variants.length} biến thể · ${p.lots.length} lô</td>
                    <td class="num-col">${weight(onHand)}</td>
                    <td class="num-col">${weight(held)}</td>
                    <td class="num-col"><strong class="${avail <= 0 ? 'text-danger' : 'text-success'}">${weight(avail)}</strong></td>
                    <td>${statusBadge}</td>
                    <td class="small">${expirySummary(p)}</td>
                    <td><div class="cell-actions stock-row-actions">
                        <a class="btn btn-outline btn-sm" href="/${BO.owner ? 'shop-owner' : 'staff'}/chi-tiet-ton-kho?id=${esc(p.id)}">Chi tiết</a>
                        <button class="btn btn-ghost btn-sm stock-expand-btn" type="button" data-expand="${esc(p.id)}" aria-expanded="${isOpen}" aria-label="Mở rộng lô hàng của ${esc(p.name)}">${icon('chevron')}</button>
                    </div></td>
                </tr>`;

                // Hàng con: chủ shop thấy nút "Đặt ngưỡng" / "Sửa"; nút "Bỏ" hiện chỉ vẽ cho người không phải chủ shop.
                const subRow = `<tr class="stock-subrow" data-subrow="${esc(p.id)}"${isOpen ? '' : ' hidden'}>
                    <td colspan="8"><div class="stock-subrow-box">
                        <div class="stock-meta-grid">
                            <div class="stock-meta-box">
                                <span class="small muted">Biến thể bán</span>
                                <div class="stock-variants">${p.variants.length ? p.variants.map((v) => `<span class="stock-variant-chip${v.dang_ban ? '' : ' is-stopped'}">${BO.num(v.so_luong)} ${esc(v.don_vi)} · ${esc(v.sku)}${v.dang_ban ? '' : ' (ngừng bán)'}</span>`).join('') : '<span class="small muted">Chưa có biến thể</span>'}</div>
                            </div>
                            <div class="stock-meta-box">
                                <span class="small muted">Ngưỡng cảnh báo tồn thấp</span>
                                <div class="cell-actions">
                                    <strong>${t.nguong_kg == null ? 'Chưa đặt' : `${weight(t.nguong_kg)} trở xuống`}</strong>
                                    ${BO.owner ? BO.button('threshold', t.nguong_kg == null ? 'Đặt ngưỡng' : 'Sửa', p.id) : ''}
                                    ${BO.owner || t.nguong_kg == null ? '' : BO.button('clearThreshold', 'Bỏ', p.id, 'ghost')}
                                </div>
                            </div>
                        </div>
                        ${p.lots.length ? `<div class="table-wrap stock-lot-table-wrap"><table class="data-table stock-lot-table"><thead><tr><th>Lô</th><th>Ngày nhập</th><th>Hạn sử dụng</th><th class="num-col">Giá nhập/kg</th><th class="num-col">Nhập ban đầu</th><th class="num-col">Đã bán</th><th class="num-col">Thực tế</th><th class="num-col">Đang giữ</th><th class="num-col">Còn bán được</th>${BO.owner ? '' : '<th>Thao tác</th>'}</tr></thead>
                        <tbody>${[...p.lots].sort((a, b) => a.han_dung.localeCompare(b.han_dung) || a.id - b.id).map(lotRows).join('')}</tbody></table></div>` : '<p class="small muted m-0">Sản phẩm chưa có lô hàng nào.</p>'}
                    </div></td>
                </tr>`;

                return mainRow + subRow;
            }).join('');

            // Đưa bảng lên trang; không có sản phẩm thì hiện thông báo trống.
            productHost.innerHTML = sorted.length
                ? `<div class="table-wrap"><table class="data-table stock-main-table">
                    <thead><tr>
                        <th>Sản phẩm &amp; SKU</th>
                        <th>Biến thể / lô</th>
                        <th class="num-col">Tồn thực tế</th>
                        <th class="num-col">Đang giữ</th>
                        <th class="num-col" aria-sort="none"><button type="button" class="stock-sort-btn" data-sort-avail>Khả dụng <span aria-hidden="true" data-sort-icon>↕</span></button></th>
                        <th>Trạng thái</th>
                        <th>Hạn sử dụng</th>
                        <th>Thao tác</th>
                    </tr></thead>
                    <tbody>${bodyHtml}</tbody>
                </table></div>
                <div class="empty-state" data-empty hidden>Không có sản phẩm phù hợp bộ lọc.</div>`
                : '<div class="empty-state">Chưa có sản phẩm trong kho.</div>';
            // Áp lại sắp xếp và bộ lọc đang chọn, để tải lại không mất lựa chọn.
            applySort();
            applyFilters();
        });
    };
    // Lần tải đầu khi mở trang.
    loadProducts();

    // Ô "Lý do" bắt buộc, dùng trong hộp thoại điều chỉnh.
    const reason = BO.input('ly_do', 'Lý do', { attrs: 'required maxlength="255"', cls: 'full' });
    // Tạo lỗi cùng dạng lỗi 422 của server để form báo ngay tại ô nhập, không cần gọi BE.
    const reject = (field, message) => { throw Object.assign(new Error(message), { status: 422, data: { field } }); };
    // Gửi phiếu kho: POST /phieu-kho, xong thì thông báo và tải lại dữ liệu.
    async function create(body, done) {
        await BO.send('/api/quan-tri/phieu-kho', body);
        toast(done);
        loadProducts();
    }

    // Điều chỉnh theo kg của cả lô: gửi số kg đếm thực, server tự tính chênh lệch và xử lý phần gói bên dưới.
    // Điều chỉnh (staff): POST …/phieu-kho -> InventoryController.create -> InventoryService.create
    //   Gửi: loai = dieu_chinh, lo_id, khoi_luong_kg (kg đếm thực), ly_do. Xong: toast, tải lại màn.
    // BE tự làm: tự tính chênh lệch với sổ kho; thiếu thì trừ kg thô rồi hủy gói trống; thừa thì cộng.
    function adjust(loId) {
        const lot = lotKg.get(Number(loId));
        // Hộp thoại: chọn tăng hoặc giảm và số kg; kiểm tra xong mới gửi.
        const form = BO.form(`Điều chỉnh tồn, lô ${lot.ma}`,
            `<p>Sổ kho ghi lô còn <strong>${weight(lot.onHand)}</strong>. <span data-diff></span></p><div class="form-grid">
             ${BO.select('kieu', 'Cách điều chỉnh', [['tang', 'Tăng thêm'], ['giam', 'Giảm bớt']], 'tang', { attrs: 'required' })}
             ${BO.input('so_kg', 'Số kg', { type: 'number', attrs: 'required min="0" step="any"' })}${reason}</div>`,
            (v) => {
                const target = targetKg(v.kieu, v.so_kg);
                if (target < 0) reject('so_kg', 'Giảm nhiều hơn số kg đang có.');
                if (Math.round((target - lot.onHand) * 1000) === 0) reject('so_kg', 'Không thay đổi tồn, không cần điều chỉnh.');
                return create({ loai: 'dieu_chinh', lo_id: Number(loId), khoi_luong_kg: target, ly_do: v.ly_do }, 'Đã điều chỉnh tồn.');
            });
        // Server nhận số kg đếm thực của lô; tăng/giảm quy về số đó ở đây.
        const targetKg = (kieu, kg) => Math.round((lot.onHand + (kieu === 'giam' ? -Number(kg) : Number(kg))) * 1000) / 1000;
        // Đang gõ thì hiện ngay số chênh lệch để người dùng kiểm trước khi lưu.
        form.addEventListener('input', () => {
            const n = form.elements.so_kg.value, d = Math.round((targetKg(form.elements.kieu.value, n) - lot.onHand) * 1000) / 1000;
            $('[data-diff]', form).textContent = n === '' ? '' : `Chênh lệch: ${d > 0 ? '+' : ''}${BO.num(d)} kg.`;
        });
    }

    // thresholdUrl: đường dẫn API ngưỡng; saved: thông báo rồi tải lại màn.
    const thresholdUrl = (id) => `/api/quan-tri/ton-kho/san-pham/${encodeURIComponent(id)}/nguong`;
    const saved = (message) => { toast(message); loadProducts(); };

    // Chủ shop chọn đơn vị gam hoặc kg trong hộp thoại; server luôn nhận kg.
    // Đặt ngưỡng / Sửa (chủ shop): PUT …/ton-kho/san-pham/{id}/nguong -> InventoryController.setLowStock
    //   -> InventoryService.setLowStock. Gửi: nguong_kg (FE đã đổi gam sang kg). Xong: toast, tải lại màn.
    // BE tự làm: chỉ nhận sản phẩm của cửa hàng mình; nguong_kg = null nghĩa là bỏ ngưỡng.
    function threshold(id) {
        const t = total.get(Number(id)) ?? {};
        const current = t.nguong_kg == null ? null : Number(t.nguong_kg);
        // Ngưỡng dưới 1 kg thì mở hộp thoại bằng đơn vị gam cho dễ đọc.
        const inGram = current != null && current < 1;
        // Đổi giá trị người nhập về kg, tối thiểu 1 gam, rồi mới gửi.
        BO.form(`Ngưỡng cảnh báo: ${t.ten_san_pham ?? ''}`,
            `<p class="muted">Tổng kho hiện tại: <strong>${weight(t.tong_kg ?? 0)}</strong>. Khi tổng kho còn bằng hoặc dưới mức này, hệ thống báo tồn thấp.</p>
             <div class="form-grid">${BO.input('gia_tri', 'Mức cảnh báo', { type: 'number', value: current == null ? '' : inGram ? Math.round(current * 1e6) / 1e3 : current, attrs: 'required min="0" step="any"' })}
             ${BO.select('don_vi', 'Đơn vị', [['kg', 'kg'], ['g', 'gam (g)']], inGram ? 'g' : 'kg', { attrs: 'required' })}</div>`,
            async (v) => {
                const kg = v.don_vi === 'g' ? Number(v.gia_tri) / 1000 : Number(v.gia_tri);
                if (!(kg >= 0.001)) reject('gia_tri', 'Mức cảnh báo tối thiểu là 1 gam.');
                await BO.send(thresholdUrl(id), { nguong_kg: kg }, 'PUT');
                saved('Đã lưu ngưỡng cảnh báo.');
            });
    }

    // Bỏ ngưỡng: PUT …/ton-kho/san-pham/{id}/nguong -> InventoryController.setLowStock
    //   -> InventoryService.setLowStock. Gửi: nguong_kg = null (không hỏi lại). Xong: toast, tải lại.
    async function clearThreshold(id) {
        await BO.send(thresholdUrl(id), { nguong_kg: null }, 'PUT');
        saved('Đã bỏ ngưỡng cảnh báo.');
    }

    // Xem và in QR (stockQr, định nghĩa ở tem-qr.js): GET …/lo/{id} -> BatchController.get
    //   -> BatchService.get. Gửi: không có body. Xong: mở hộp QR (có nút In tem).
    // Gắn các nút có data-action trong bảng với hàm xử lý tương ứng.
    BO.on(BO.app, { adjust, threshold, clearThreshold, stockQr });
})();
