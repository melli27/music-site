/** Backend base URL; every API service builds its URLs from this. */
export const API_URL = 'http://127.0.0.1:8080/api/v1';

export const LOGIN_URL = `${API_URL}/oauth2/authorization/spotify`;
export const LOGOUT_URL = `${API_URL}/logout`;

/** CSRF cookie set by the backend (readable because cookies ignore the port) and the header it expects. */
export const XSRF_COOKIE = 'XSRF-TOKEN';
export const XSRF_HEADER = 'X-XSRF-TOKEN';
