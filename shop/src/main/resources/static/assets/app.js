const CATEGORY_NAMES = {
    FASHION: '服装', DIGITAL: '数码', HOME: '家居', FOOD: '食品', BOOKS: '图书', SPORTS: '体育'
};
const CATEGORY_CODES = ['FASHION', 'DIGITAL', 'HOME', 'FOOD', 'BOOKS', 'SPORTS'];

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

function categoryName(code) {
    return CATEGORY_NAMES[code] || code || '其他';
}

function orderStatusName(status) {
    if (status === 'PAID') return '待发货';
    if (status === 'SHIPPED') return '已发货';
    return status || '-';
}

function orderStatusClass(status) {
    if (status === 'SHIPPED') return 'badge-green';
    if (status === 'PAID') return 'badge-amber';
    return 'badge';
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
        error.code = data.code || '';
        throw error;
    }
    return data;
}

function currentLocalPath() {
    return location.pathname + location.search;
}

async function requireUser() {
    try {
        const me = await api('api/auth/me');
        if (me.type !== 'user') {
            location.href = 'login.html?role=admin';
            throw new Error('当前登录身份不是普通用户');
        }
        return me;
    } catch (error) {
        if (error.status === 401) {
            location.href = 'login.html?returnUrl=' + encodeURIComponent(currentLocalPath());
        }
        throw error;
    }
}

async function requireAdmin() {
    try {
        const me = await api('api/auth/me');
        if (me.type !== 'admin') {
            location.href = 'login.html?role=admin';
            throw new Error('当前登录身份不是商家');
        }
        return me;
    } catch (error) {
        if (error.status === 401) {
            location.href = 'login.html?role=admin&returnUrl=' + encodeURIComponent(currentLocalPath());
        }
        throw error;
    }
}

function logout() {
    api('api/auth/logout', { method: 'POST' }).catch(() => {}).finally(() => location.replace('login.html'));
}

function adminLogout() {
    api('api/auth/logout', { method: 'POST' }).catch(() => {}).finally(() => location.replace('login.html?role=admin'));
}

// 统一渲染 C 端顶部用户区：手机号+用户 按钮，下拉“收货信息 / 修改密码”，右侧保留“退出登录”。
function initUserHeader(me) {
    const box = document.getElementById('userbox');
    if (!box) return;
    const label = (me.phone || me.uid || '') + '用户';
    box.innerHTML =
        '<div class="user-menu">' +
        '<button class="user-btn" type="button" id="userMenuBtn">' + esc(label) + '<span class="caret">▾</span></button>' +
        '<div class="user-dropdown hidden" id="userDropdown">' +
        '<a href="addresses.html">收货信息</a>' +
        '<a href="change-password.html">修改密码</a>' +
        '</div></div>' +
        '<button class="logout-link" type="button" onclick="logout()">退出登录</button>';
    const button = document.getElementById('userMenuBtn');
    const dropdown = document.getElementById('userDropdown');
    button.onclick = event => {
        event.stopPropagation();
        dropdown.classList.toggle('hidden');
    };
    dropdown.onclick = event => event.stopPropagation();
    document.addEventListener('click', () => dropdown.classList.add('hidden'));
}

function safeReturn(returnUrl, role) {
    if (!returnUrl || !returnUrl.startsWith('/') || returnUrl.startsWith('//')) {
        return role === 'admin' ? 'admin.html' : 'index.html';
    }
    if (returnUrl.indexOf('login.html') >= 0 || returnUrl.indexOf('register.html') >= 0) {
        return role === 'admin' ? 'admin.html' : 'index.html';
    }
    if (role === 'admin') {
        return returnUrl.startsWith('/admin.html') ? returnUrl : 'admin.html';
    }
    if (returnUrl.indexOf('admin') >= 0) {
        return 'index.html';
    }
    return returnUrl;
}

function recordClick(productId) {
    const url = 'api/products/' + encodeURIComponent(productId) + '/click';
    if (navigator.sendBeacon) {
        navigator.sendBeacon(url, new Blob([JSON.stringify({ product_id: productId })], { type: 'application/json' }));
    } else {
        fetch(url, { method: 'POST', keepalive: true, credentials: 'same-origin' }).catch(() => {});
    }
}

function showMsg(el, text, ok = false) {
    if (!el) return;
    el.textContent = text;
    el.classList.toggle('ok', ok);
}

async function refreshCartCount() {
    const el = document.getElementById('cartCount');
    if (!el) return;
    try {
        const items = await api('api/cart');
        const count = items.reduce((sum, item) => sum + Number(item.quantity || 0), 0);
        el.textContent = count > 0 ? '(' + count + ')' : '';
    } catch (error) {
        el.textContent = '';
    }
}

function categoryOptions(selected) {
    return CATEGORY_CODES.map(code => '<option value="' + code + '"' + (code === selected ? ' selected' : '') + '>' + categoryName(code) + '</option>').join('');
}
