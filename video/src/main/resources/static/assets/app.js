const CATEGORY_NAMES = {
    DIGITAL: '数码电子', FASHION: '服饰鞋包', BEAUTY: '美妆个护', FOOD: '食品饮料',
    HOME: '家居日用', SPORTS: '运动户外', BOOKS: '图书文创', OTHER: '其他'
};

function esc(value) {
    return String(value == null ? '' : value)
        .replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;').replaceAll("'", '&#039;');
}

function money(value) {
    const n = Number(value);
    return Number.isFinite(n) ? n.toFixed(2) : '0.00';
}

function when(value) {
    if (!value) return '';
    return String(value).replace('T', ' ').slice(0, 19);
}

async function api(path, options = {}) {
    const opts = { ...options, headers: { ...(options.headers || {}) } };
    if (opts.body && typeof opts.body !== 'string') {
        opts.headers['Content-Type'] = 'application/json';
        opts.body = JSON.stringify(opts.body);
    }
    const response = await fetch(path, opts);
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
        const error = new Error(data.error || '请求失败');
        error.status = response.status;
        throw error;
    }
    return data;
}

async function requireUser() {
    try {
        return await api('api/me');
    } catch (error) {
        if (error.status === 401) {
            location.href = 'login?returnUrl=' + encodeURIComponent(location.pathname + location.search);
            throw error;
        }
        throw error;
    }
}

async function requireAdmin() {
    try {
        return await api('api/admin/me');
    } catch (error) {
        if (error.status === 401) {
            location.href = 'admin-login.html';
            throw error;
        }
        throw error;
    }
}

function logout() {
    location.href = 'logout';
}

function adminLogout() {
    api('api/admin/logout', { method: 'POST' }).finally(() => location.href = 'admin-login.html');
}

function showMsg(el, text, ok = false) {
    if (!el) return;
    el.textContent = text;
    el.classList.toggle('ok', ok);
}

function categoryName(code) {
    return CATEGORY_NAMES[code] || code || '其他';
}

