const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

test('owner can save all-day intake with disabled time inputs and switch back to scheduled hours', async () => {
    const fields = { gio_mo: { value: '00:00' }, gio_dong: { value: '00:00' } };
    const form = { elements: { namedItem: (name) => fields[name] } };
    const allDay = { checked: true, addEventListener(_event, fn) { this.change = fn; } };
    const button = { parentElement: {} };
    const sent = [], errors = [];
    const context = {
        BO: {
            app: {}, input: () => '', clearErrors() {}, validate: () => true,
            get: async () => ({ gio_mo: '00:00', gio_dong: '00:00' }),
            send: async (url, data, method) => { sent.push({ url, data, method }); return data; },
            fieldError: (_form, field) => errors.push(field),
            serverError: (_form, error) => { throw error; }
        },
        $: (selector) => selector === '#hoursForm' ? form : selector === '#allDay' ? allDay : button,
        FormData: class {
            *[Symbol.iterator]() {
                for (const [key, field] of Object.entries(fields)) {
                    if (!field.disabled) yield [key, field.value];
                }
            }
        },
        toast() {}, esc: (text) => text
    };
    vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/shop-owner/cau-hinh-ban-hang.js', 'utf8'), context);
    await new Promise(setImmediate);
    assert.equal(fields.gio_mo.disabled, true);
    assert.equal(fields.gio_dong.required, false);
    await form.onsubmit({ preventDefault() {} });
    assert.equal(sent[0].method, 'PUT');
    assert.equal(sent[0].data.gio_mo, '00:00');
    assert.equal(sent[0].data.gio_dong, '00:00');

    allDay.checked = false;
    allDay.change();
    assert.equal(fields.gio_mo.disabled, false);
    assert.equal(fields.gio_dong.required, true);
    await form.onsubmit({ preventDefault() {} });
    assert.deepEqual(errors, ['gio_dong']);
    assert.equal(sent.length, 1, 'invalid hours must not overwrite all-day settings');
    fields.gio_mo.value = '07:00';
    fields.gio_dong.value = '21:00';
    await form.onsubmit({ preventDefault() {} });
    assert.equal(sent.length, 2);
    assert.equal(sent[1].data.gio_mo, '07:00');
    assert.equal(sent[1].data.gio_dong, '21:00');
});
