import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { MemoryRouter, useLocation } from 'react-router-dom';
import i18n from '../../i18n/index.js';
import { authStore } from '../../store/authStore.js';
import { notificationStore } from '../../store/notificationStore.js';
import { notificationService } from '../../services/notificationService.js';
import NotificationCenter from './NotificationCenter.jsx';

let handlers;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  authStore.setAccessToken('test-token');
  notificationStore.setUnreadCount(0);
  vi.spyOn(notificationService, 'subscribe').mockImplementation((callbacks) => {
    handlers = callbacks;
    return { close: vi.fn() };
  });
  vi.spyOn(notificationService, 'getNotificationCount').mockResolvedValue({ count: 1 });
  vi.spyOn(notificationService, 'getNotificationList').mockResolvedValue([]);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  authStore.clear();
});

it('재연결에서 건수와 열린 목록을 다시 조회하고 중복 알림을 표시하지 않는다', async () => {
  render(<MemoryRouter><NotificationCenter /></MemoryRouter>);
  await act(async () => { await handlers.onOpen(); });
  expect(notificationService.getNotificationCount).toHaveBeenCalledTimes(1);

  fireEvent.click(screen.getByRole('button', { name: /Notifications/ }));
  await waitFor(() => expect(notificationService.getNotificationList).toHaveBeenCalledTimes(1));
  await act(async () => { await handlers.onOpen(); });
  expect(notificationService.getNotificationCount).toHaveBeenCalledTimes(3);
  expect(notificationService.getNotificationList).toHaveBeenCalledTimes(2);

  const event = { data: JSON.stringify({ notificationId: 9, contentId: '12', pubNickname: 'Mina', type: 'LIKE', isRead: false }) };
  act(() => { handlers.onMessage(event); handlers.onMessage(event); });
  expect(screen.getAllByText('Mina liked your tag note.')).toHaveLength(1);
});

it('marks one notification as read on the current page and keeps mark-all available', async () => {
  notificationService.getNotificationList.mockResolvedValue([
    { notificationId: 9, contentId: '12', pubNickname: 'Mina', type: 'LIKE', isRead: false },
    { notificationId: 10, contentId: '15', pubNickname: 'Lee', type: 'COMMENT', isRead: false },
  ]);
  const markRead = vi.spyOn(notificationService, 'setAsRead').mockResolvedValue(null);
  const markAll = vi.spyOn(notificationService, 'setAllAsRead').mockResolvedValue(null);
  render(<MemoryRouter initialEntries={['/my']}><NotificationCenter /><CurrentPath /></MemoryRouter>);

  fireEvent.click(screen.getByRole('button', { name: /Notifications/ }));
  const notification = await screen.findByRole('button', { name: /Mina/ });
  fireEvent.click(notification);
  await waitFor(() => expect(notification).toHaveClass('read'));
  expect(markRead).toHaveBeenCalledWith(9);
  expect(screen.getByText('/my')).toBeInTheDocument();

  fireEvent.click(screen.getByRole('button', { name: i18n.t('community:notifications.allRead') }));
  await waitFor(() => expect(screen.getByRole('button', { name: /Lee/ })).toHaveClass('read'));
  expect(markAll).toHaveBeenCalledOnce();
});

function CurrentPath() {
  return <p>{useLocation().pathname}</p>;
}
