import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { accountService } from '../services/accountService.js';
import { authService } from '../services/authService.js';
import { authStore, useAuthStore } from '../store/authStore.js';
import { routes } from '../utils/routes.js';
import UserAvatar from '../components/common/UserAvatar.jsx';
import '../styles/myPage.css';

const SECTIONS = ['tags', 'settings', 'account'];

function SectionIcon({ section }) {
  const paths = {
    tags: 'M9 3 7 21M17 3l-2 18M3 9h18M2 15h18',
    settings: 'M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z',
    account: 'M12 3 3 7v5c0 5 9 9 9 9s9-4 9-9V7l-9-4ZM8 12l3 3 5-6',
  };
  return <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round"><path d={paths[section]} /></svg>;
}

export default function MyPage() {
  const { t } = useTranslation('myPage');
  const navigate = useNavigate();
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated);
  const displayNickname = useAuthStore((state) => state.nickname);
  const [section, setSection] = useState('tags');
  const [nickname, setNickname] = useState('');
  const [nicknameState, setNicknameState] = useState({ loading: false, error: '', saved: '' });
  const [accountState, setAccountState] = useState({ loading: false, error: '' });
  const [confirmWithdrawal, setConfirmWithdrawal] = useState(false);

  useEffect(() => {
    if (!isAuthenticated && !accountState.loading) navigate(routes.login, { replace: true });
  }, [accountState.loading, isAuthenticated, navigate]);

  if (!isAuthenticated) return null;

  const selectSection = (next) => {
    if (next === section) return;
    setSection(next);
    setConfirmWithdrawal(false);
  };

  const saveNickname = async (event) => {
    event.preventDefault();
    const next = nickname;
    if (!next || next.length > 20 || /\s/.test(next)) {
      setNicknameState({ loading: false, error: 'nicknameInvalid', saved: '' });
      return;
    }
    setNicknameState({ loading: true, error: '', saved: '' });
    try {
      const response = await accountService.changeNickname(next);
      authStore.setNickname(response.nickname);
      setNicknameState({ loading: false, error: '', saved: response.nickname });
      setNickname('');
    } catch (error) {
      setNicknameState({ loading: false, error: error?.exceptionCode === 'NICKNAME_ALREADY_EXISTS' ? 'nicknameExists' : 'nicknameFailed', saved: '' });
    }
  };

  const logout = async () => {
    if (accountState.loading) return;
    setAccountState({ loading: true, error: '' });
    let failed = false;
    try {
      await authService.logout();
    } catch {
      failed = true;
    } finally {
      authStore.clear();
      navigate(failed ? routes.login : routes.home, {
        state: failed ? { messageKey: 'oauth.logoutFailed' } : undefined,
      });
    }
  };

  const withdraw = async () => {
    if (!confirmWithdrawal || accountState.loading) return;
    setAccountState({ loading: true, error: '' });
    try {
      await accountService.withdraw();
      authStore.clear();
      navigate(routes.home, { replace: true });
    } catch {
      setAccountState({ loading: false, error: 'withdrawFailed' });
    }
  };

  return (
    <section className="my-page" aria-labelledby="my-page-title">
      <header className="my-page-header">
        <div className="my-page-profile">
          <UserAvatar name={displayNickname || t('accountFallback')} />
          <div className="my-page-profile-copy">
            <p className="my-page-eyebrow">{t('profile.label')}</p>
            <h1 id="my-page-title">{displayNickname || t('accountFallback')}</h1>
          </div>
        </div>
        <button className="my-page-edit-profile" onClick={() => selectSection('settings')} type="button">
          <SectionIcon section="settings" />{t('profile.edit')}
        </button>
      </header>

      <div className="my-page-layout">
        <nav aria-label={t('sectionNavigation')} className="my-page-nav">
          {SECTIONS.map((item) => (
            <button aria-current={section === item ? 'page' : undefined} className="my-page-nav-item" key={item} onClick={() => selectSection(item)} type="button">
              <SectionIcon section={item} />
              <span>{t(`sections.${item}`)}</span>
              <span className="my-page-nav-arrow" aria-hidden="true">›</span>
            </button>
          ))}
        </nav>

        <div className="my-page-panel">
          {section === 'tags' ? (
            <section aria-label={t('sections.tags')}>
              <div className="my-page-empty">
                <span aria-hidden="true" className="my-page-empty-mark"><SectionIcon section="tags" /></span>
                <div className="my-page-empty-copy">
                  <p>{t('tags.unavailable')}</p>
                  <span className="my-page-empty-description">{t('tags.exploreDescription')}</span>
                  <Link className="my-page-explore" to={routes.genres}>{t('explore')}<span aria-hidden="true">↗</span></Link>
                </div>
              </div>
            </section>
          ) : null}

          {section === 'settings' ? (
            <section aria-labelledby="my-settings-title">
              <h2 id="my-settings-title">{t('sections.settings')}</h2>
              <form className="my-page-form" onSubmit={saveNickname}>
                <label htmlFor="my-page-nickname">{t('settings.nickname')}</label>
                <input aria-describedby="my-page-nickname-hint" aria-invalid={Boolean(nicknameState.error)} autoComplete="nickname" id="my-page-nickname" maxLength={20} placeholder={displayNickname || t('accountFallback')} onChange={(event) => setNickname(event.target.value)} value={nickname} />
                <p className="my-page-hint" id="my-page-nickname-hint">{t('settings.hint')}</p>
                {nicknameState.error ? <p className="my-page-error" role="alert">{t(`settings.${nicknameState.error}`)}</p> : null}
                {nicknameState.saved ? <p className="my-page-success" role="status">{t('settings.saved', { nickname: nicknameState.saved })}</p> : null}
                <button className="my-page-primary" disabled={nicknameState.loading || !nickname.trim()} type="submit">{nicknameState.loading ? t('settings.saving') : t('settings.save')}</button>
              </form>
            </section>
          ) : null}

          {section === 'account' ? (
            <section aria-labelledby="my-account-title">
              <h2 id="my-account-title">{t('sections.account')}</h2>
              <div className="my-page-account-action">
                <div><h3>{t('account.logout')}</h3><p>{t('account.logoutDescription')}</p></div>
                <button disabled={accountState.loading} onClick={logout} type="button">{t('account.logout')}</button>
              </div>
              <div className="my-page-account-action">
                <div><h3>{t('account.withdraw')}</h3><p>{t('account.withdrawDescription')}</p></div>
                <button disabled={accountState.loading} onClick={() => setConfirmWithdrawal(true)} type="button">{t('account.withdraw')}</button>
              </div>
              {confirmWithdrawal ? (
                <div className="my-page-withdraw-confirm" role="group" aria-label={t('account.confirmTitle')}>
                  <h3>{t('account.confirmTitle')}</h3>
                  <p>{t('account.confirmDescription')}</p>
                  <div>
                    <button disabled={accountState.loading} onClick={() => setConfirmWithdrawal(false)} type="button">{t('account.cancel')}</button>
                    <button disabled={accountState.loading} onClick={withdraw} type="button">{accountState.loading ? t('account.processing') : t('account.confirm')}</button>
                  </div>
                </div>
              ) : null}
              {accountState.error ? <p className="my-page-error" role="alert">{t(`account.${accountState.error}`)}</p> : null}
            </section>
          ) : null}
        </div>
      </div>
    </section>
  );
}
