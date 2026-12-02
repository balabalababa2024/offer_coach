import request from './request';

/** 登录 / 注册 / 刷新 响应的用户信息 */
export interface CurrentUserDTO {
  id: number;
  externalId: string;
  email: string;
  username: string;
  displayName: string;
  role: string;
}

/** 登录 / 注册 / 刷新 响应 */
export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  accessTokenTtlMinutes: number;
  refreshTokenTtlDays: number;
  user: CurrentUserDTO;
}

export interface LoginRequest {
  /** 邮箱或用户名 */
  identifier: string;
  password: string;
}

export interface RegisterRequest {
  email: string;
  username: string;
  password: string;
  displayName?: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export const authApi = {
  register(data: RegisterRequest): Promise<AuthResponse> {
    return request.post<AuthResponse>('/api/auth/register', data);
  },

  login(data: LoginRequest): Promise<AuthResponse> {
    return request.post<AuthResponse>('/api/auth/login', data);
  },

  refresh(refreshToken: string): Promise<AuthResponse> {
    return request.post<AuthResponse>('/api/auth/refresh', { refreshToken });
  },

  /** 获取当前登录用户信息（需要 Bearer token） */
  getMe(): Promise<CurrentUserDTO> {
    return request.get<CurrentUserDTO>('/api/auth/me');
  },

  logout(): Promise<void> {
    return request.post<void>('/api/auth/logout');
  },
};
