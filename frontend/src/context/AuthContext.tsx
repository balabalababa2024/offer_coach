import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { authApi, type AuthResponse, type CurrentUserDTO } from '../api/auth';
import { authStorage } from '../api/request';

const USER_KEY = 'interview_user';

interface AuthContextValue {
  user: CurrentUserDTO | null;
  /** 是否已经持有 access token（即认为已登录） */
  isAuthenticated: boolean;
  /** 应用启动时从 localStorage 恢复 user 信息（同步），但不请求 /me 校验 */
  isInitializing: boolean;
  login: (identifier: string, password: string) => Promise<AuthResponse>;
  register: (data: {
    email: string;
    username: string;
    password: string;
    displayName?: string;
  }) => Promise<AuthResponse>;
  logout: () => void;
  /** 调 /me 刷新当前用户信息（例如头像更新后） */
  refreshMe: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function loadUserFromStorage(): CurrentUserDTO | null {
  const raw = localStorage.getItem(USER_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as CurrentUserDTO;
  } catch {
    return null;
  }
}

function saveUser(user: CurrentUserDTO | null): void {
  if (user) {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
  } else {
    localStorage.removeItem(USER_KEY);
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<CurrentUserDTO | null>(() => loadUserFromStorage());
  const [isInitializing, setIsInitializing] = useState(true);

  // 启动时校验 token 有效性（后台静默）
  useEffect(() => {
    const token = authStorage.getAccessToken();
    if (token) {
      authApi
        .getMe()
        .then((me) => {
          setUser(me);
          saveUser(me);
        })
        .catch(() => {
          // token 可能过期了，清掉让用户重新登录
          authStorage.clear();
          saveUser(null);
          setUser(null);
        })
        .finally(() => setIsInitializing(false));
    } else {
      setIsInitializing(false);
    }
  }, []);

  const isAuthenticated = !!authStorage.getAccessToken();

  const login = useCallback(async (identifier: string, password: string) => {
    const res = await authApi.login({ identifier, password });
    authStorage.setAccessToken(res.accessToken);
    saveUser(res.user);
    setUser(res.user);
    return res;
  }, []);

  const register = useCallback(
    async (data: {
      email: string;
      username: string;
      password: string;
      displayName?: string;
    }) => {
      const res = await authApi.register(data);
      authStorage.setAccessToken(res.accessToken);
      saveUser(res.user);
      setUser(res.user);
      return res;
    },
    []
  );

  const logout = useCallback(() => {
    // 清本地即可（后端无状态不做黑名单）
    authStorage.clear();
    saveUser(null);
    setUser(null);
  }, []);

  const refreshMe = useCallback(async () => {
    const me = await authApi.getMe();
    saveUser(me);
    setUser(me);
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated,
      isInitializing,
      login,
      register,
      logout,
      refreshMe,
    }),
    [user, isAuthenticated, isInitializing, login, register, logout, refreshMe]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth 必须在 <AuthProvider> 内使用');
  }
  return ctx;
}
