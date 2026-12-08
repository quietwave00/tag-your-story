import { createStore } from './createStore.js';
import { tokenStorage } from '../utils/tokenStorage.js';
import { profileStorage } from '../utils/profileStorage.js';

function getInitialAuthState() {
  const accessToken = tokenStorage.getAccessToken();

  return {
    accessToken,
    sessionVersion: 0,
    isAuthenticated: Boolean(accessToken),
    nickname: accessToken ? profileStorage.getNickname() : null,
  };
}

const store = createStore(getInitialAuthState());

export const authStore = {
  ...store,

  setAccessToken(token, { preserveSession = false } = {}) {
    const sessionVersion = store.getState().sessionVersion + (preserveSession ? 0 : 1);
    tokenStorage.setAccessToken(token);
    store.setState({ ...getInitialAuthState(), sessionVersion });
  },

  refreshFromStorage() {
    const current = store.getState();
    const next = getInitialAuthState();
    store.setState({ ...next, sessionVersion: current.sessionVersion + (next.accessToken !== current.accessToken ? 1 : 0) });
  },

  setNickname(nickname) {
    profileStorage.setNickname(nickname);
    store.setState({ nickname: nickname || null });
  },

  clear() {
    tokenStorage.clearAuth();
    profileStorage.clear();
    store.setState({
      sessionVersion: store.getState().sessionVersion + 1,
      accessToken: null,
      isAuthenticated: false,
      nickname: null,
    });
  },
};

export function useAuthStore(selector) {
  return authStore.useStore(selector);
}
