const NEWS_CATEGORIES = [
    { code: 'HOME', name: '首页' },
    { code: 'TECH', name: '科技' },
    { code: 'EDU', name: '教育' },
    { code: 'FINANCE', name: '财经' },
    { code: 'INTL', name: '国际' },
    { code: 'SPORTS', name: '体育' },
    { code: 'ENT', name: '娱乐' }
];

const NEWS_CATEGORY_NAMES = {
    TECH: '科技', EDU: '教育', FINANCE: '财经', INTL: '国际', SPORTS: '体育', ENT: '娱乐'
};

const NEWS_AD_CONTEXT = {
    TECH: 'DIGITAL', EDU: 'BOOKS', FINANCE: 'BOOKS', INTL: 'BOOKS', SPORTS: 'SPORTS', ENT: 'FOOD'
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
    return String(value).replace('T', ' ').slice(0, 16);
}

function newsCategoryName(code) {
    return NEWS_CATEGORY_NAMES[code] || code || '资讯';
}

async function api(path, options = {}) {
    const opts = { ...options, headers: { ...(options.headers || {}) } };
    const isForm = typeof FormData !== 'undefined' && opts.body instanceof FormData;
    if (opts.body && !isForm && typeof opts.body !== 'string') {
        opts.headers['Content-Type'] = 'application/json';
        opts.body = JSON.stringify(opts.body);
    }
    const response = await fetch(path, opts);
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
        const error = new Error(data.error || '请求失败');
        error.status = response.status;
        error.code = data.code;
        throw error;
    }
    return data;
}

async function requireUser() {
    try {
        const me = await api('api/auth/me');
        if (me.type !== 'user') {
            location.replace('login.html');
            throw new Error('请先登录');
        }
        return me;
    } catch (error) {
        if (error.status === 401) {
            location.replace('login.html?returnUrl=' + encodeURIComponent(location.pathname + location.search));
        }
        throw error;
    }
}

async function requireAdmin() {
    try {
        return await api('api/admin/me');
    } catch (error) {
        if (error.status === 401) {
            location.replace('login.html?role=admin');
        }
        throw error;
    }
}

function logout() {
    api('api/auth/logout', { method: 'POST' }).finally(() => location.replace('login.html'));
}

function adminLogout() {
    api('api/auth/logout', { method: 'POST' }).finally(() => location.replace('login.html?role=admin'));
}

function userDisplayName(me) {
    return ((me && me.phone) || (me && me.uid) || '') + '用户';
}

/**
 * 顶栏右上角“手机号+用户”按钮，点击后展开收藏夹入口。
 */
function initUserMenu(me) {
    const name = document.getElementById('userName');
    if (name) name.textContent = userDisplayName(me);
    const button = document.getElementById('userMenuBtn');
    const dropdown = document.getElementById('userDropdown');
    if (!button || !dropdown) return;
    const close = () => {
        dropdown.classList.add('hidden');
        button.setAttribute('aria-expanded', 'false');
    };
    button.addEventListener('click', event => {
        event.stopPropagation();
        const opened = !dropdown.classList.contains('hidden');
        dropdown.classList.toggle('hidden', opened);
        button.setAttribute('aria-expanded', String(!opened));
    });
    document.addEventListener('click', event => {
        if (!event.target.closest('.user-menu')) close();
    });
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape') close();
    });
}

async function demoLoginUser(remember) {
    const phone = '138000';
    const codeData = await api('api/auth/code', { method: 'POST', body: { phone } });
    await api('api/auth/login', {
        method: 'POST',
        body: { phone, password: '123456', code: codeData.code, remember: !!remember }
    });
}

async function demoLoginAdmin(remember) {
    await api('api/auth/admin-login', {
        method: 'POST',
        body: { username: 'newsadmin', password: '123456', remember: !!remember }
    });
}

function showMsg(el, text, ok = false) {
    if (!el) return;
    el.textContent = text;
    el.classList.toggle('ok', ok);
}

function safeReturnUrl(value, role) {
    const fallback = role === 'admin' ? 'admin.html' : 'index.html';
    if (!value) return fallback;
    let url = String(value);
    if (url.startsWith('/')) url = url.slice(1);
    if (!url || url.startsWith('//') || url.includes('\\') || url.includes('\n') || url.includes('\r')) return fallback;
    if (role === 'admin') {
        return url.startsWith('admin.html') ? url : fallback;
    }
    if (url.startsWith('admin.html') || url.startsWith('login.html') || url.startsWith('register.html') || url.startsWith('forgot.html')) return fallback;
    return url;
}
