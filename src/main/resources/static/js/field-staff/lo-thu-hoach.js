'use strict';
(() => {
    async function receive(x, reload) {
        const lot = await CT.get('lo-thu-hoach/' + x.id);
        const pending = lot.history.filter(b => b.received_kg == null);
        if (!pending.length) { reload(); return toast('Đã xác nhận hết các lần bàn giao.', 'warning'); }
        const first = pending[0];
        const form = BO.form('Nhận kho · ' + x.lot_code,
            BO.select('handover', 'Lần bàn giao', pending.map(b => [b.id, b.recorded_at.replace('T', ' ') + ' · ' + BO.kg(b.handed_kg)]), first.id, { attrs: 'required' })
            + BO.input('received_kg', 'Khối lượng đạt (kg)', { type: 'number', attrs: 'required min="0" step="0.001"', hint: 'Nhập 0 nếu không đạt. Mỗi lần bàn giao chỉ xác nhận một lần.' })
            + '<p data-loss aria-live="polite"></p>', async data => {
                await BO.send(CT.api('ban-giao/' + data.handover + '/nhan-kho'), { received_kg: data.received_kg });
                toast('Đã xác nhận số kg đạt.');
                reload();
            }, { ok: 'Xác nhận kg đạt' });
        const { handover, received_kg: kg } = form.elements;
        kg.oninput = () => {
            form.querySelector('[data-loss]').textContent = kg.value && kg.validity.valid
                ? 'Không đạt · ' + BO.kg(Number(kg.max) - Number(kg.value)) : '';
        };
        handover.onchange = () => {
            const selected = pending.find(b => String(b.id) === handover.value);
            kg.value = kg.max = selected?.handed_kg ?? '';
            kg.oninput();
        };
        handover.onchange();
    }

    CT.listPage({ path: 'lo-thu-hoach', cols: CT.lotCols, acts: (x, reload) => {
        const actions = [['Chi tiết', () => CT.lotDetail(x)]];
        if (!['pending_qc', 'passed'].includes(x.status_code)) return actions;
        const remaining = Math.round((x.quantity_kg - x.handed_kg) * 1000) / 1000;
        if (remaining > 0) actions.push(['Bàn giao', () => CT.open('Bàn giao ' + x.lot_code,
            [['handed_kg', 'Số kg bàn giao', 'number'], ['handed_at', 'Thời gian', 'datetime-local'], ['condition_note', 'Ghi chú', 'area', true]],
            'lo/' + x.id + '/ban-giao', { done: reload, values: { handed_kg: remaining,
                handed_at: new Date().toLocaleString('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' }).slice(0, 16).replace(' ', 'T') } })]);
        if (Number(x.pending_count)) actions.push(['Xác nhận kg đạt', () => receive(x, reload)]);
        return actions;
    } });
})();
