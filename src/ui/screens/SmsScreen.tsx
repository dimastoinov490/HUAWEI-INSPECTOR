import React, { useEffect, useState } from 'react';
import { CheckCheck, Inbox, Mail, RefreshCw, Send, Trash2 } from 'lucide-react';
import { AuthSessionState } from '../../core/models/diagnosticModels';
import { SmsComposer } from '../../core/repository/SmsComposer';
import { useAppState } from '../../state/AppStateContext';
import { FilterChip, InspectorCard, SectionHeader, useThemeClass } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

export const SmsScreen: React.FC = () => {
  const {
    snapshot,
    controlState,
    palette,
    fetchSmsInbox,
    fetchSmsSent,
    markSmsRead,
    sendSms,
    deleteSms,
    setShowLoginDialog,
  } = useAppState();
  const cls = useThemeClass(palette);

  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;
  const [boxTab, setBoxTab] = useState<'inbox' | 'sent'>('inbox');
  const [phone, setPhone] = useState('');
  const [content, setContent] = useState('');
  const [showErrors, setShowErrors] = useState(false);

  useEffect(() => {
    if (isAuth) {
      void fetchSmsInbox();
      void fetchSmsSent();
    }
  }, [isAuth, fetchSmsInbox, fetchSmsSent]);

  const phoneErr = SmsComposer.phoneError(phone);
  const msgErr = SmsComposer.messageError(content);
  const compositionSummary = SmsComposer.summary(content);

  const list = boxTab === 'inbox' ? controlState.smsInbox : controlState.smsSent;
  const unreadCount = controlState.smsInbox.filter((m) => m.unread).length;

  const handleSend = (e: React.FormEvent) => {
    e.preventDefault();
    setShowErrors(true);
    if (phoneErr || msgErr) return;
    void sendSms(phone.trim(), content).then(() => {
      setContent('');
      setShowErrors(false);
    });
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">SMS-сообщения</h1>
          <p className="text-xs text-[#98ACD0]">
            Чтение входящих и отправленных сообщений SIM-карты роутера, отправка SMS
          </p>
        </div>
        {!isAuth ? (
          <button
            type="button"
            onClick={() => setShowLoginDialog(true)}
            className="px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-semibold"
          >
            Войти как admin
          </button>
        ) : (
          <button
            type="button"
            onClick={() => {
              void fetchSmsInbox();
              void fetchSmsSent();
            }}
            disabled={controlState.isBusy}
            className="px-3.5 py-2 rounded-xl border border-[#283768] text-xs font-semibold text-white hover:bg-white/5 flex items-center gap-1.5"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${controlState.isBusy ? 'animate-spin' : ''}`} />
            <span>Обновить</span>
          </button>
        )}
      </div>

      {/* Compose */}
      <InspectorCard highlighted palette={palette}>
        <SectionHeader
          title="Отправить SMS"
          subtitle="Поддержка GSM-7 и кириллицы (UCS-2)"
          icon={<Send className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        <form onSubmit={handleSend} className="space-y-3">
          <div>
            <label className="block text-xs text-[#98ACD0] mb-1">Номер получателя</label>
            <input
              type="text"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              placeholder="+79001234567 или короткий сервисный номер"
              className={`w-full rounded-xl border ${
                showErrors && phoneErr ? 'border-[#FF5F77]' : cls.borderSubtle
              } ${cls.secondarySurfaceBg} px-3.5 py-2.5 text-sm font-mono-code text-white outline-none focus:border-[#22D3EE]`}
            />
            {showErrors && phoneErr && <p className="text-xs text-[#FF5F77] mt-1">{phoneErr}</p>}
          </div>

          <div>
            <div className="flex items-center justify-between mb-1">
              <label className="text-xs text-[#98ACD0]">Текст сообщения</label>
              <span className="text-[11px] font-mono-code text-[#22D3EE]">{compositionSummary}</span>
            </div>
            <textarea
              rows={3}
              value={content}
              onChange={(e) => setContent(e.target.value)}
              placeholder="Введите текст SMS…"
              className={`w-full rounded-xl border ${
                showErrors && msgErr ? 'border-[#FF5F77]' : cls.borderSubtle
              } ${cls.secondarySurfaceBg} px-3.5 py-2.5 text-sm text-white outline-none focus:border-[#22D3EE]`}
            />
            {showErrors && msgErr && <p className="text-xs text-[#FF5F77] mt-1">{msgErr}</p>}
          </div>

          <button
            type="submit"
            disabled={!isAuth || controlState.isBusy}
            className="w-full h-10 rounded-xl bg-[#22D3EE] text-[#060A1F] text-sm font-semibold hover:brightness-110 disabled:bg-[#1A254D] disabled:text-[#6278A0] flex items-center justify-center gap-2"
          >
            <Send className="w-4 h-4" />
            <span>Отправить SMS</span>
          </button>
        </form>
      </InspectorCard>

      {/* Inbox / Sent List */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title={boxTab === 'inbox' ? 'Входящие сообщения' : 'Отправленные сообщения'}
          subtitle={controlState.smsStatusMessage || (isAuth ? `Всего: ${list.length}` : 'Требуется авторизация')}
          icon={boxTab === 'inbox' ? <Inbox className="w-4 h-4" /> : <Mail className="w-4 h-4" />}
          accentColor={BrandColors.success}
        />

        <div className="flex gap-2 mb-3">
          <FilterChip
            selected={boxTab === 'inbox'}
            label={`Входящие (${controlState.smsInbox.length}${unreadCount > 0 ? `, новых: ${unreadCount}` : ''})`}
            onClick={() => setBoxTab('inbox')}
          />
          <FilterChip
            selected={boxTab === 'sent'}
            label={`Отправленные (${controlState.smsSent.length})`}
            onClick={() => setBoxTab('sent')}
          />
        </div>

        {!isAuth ? (
          <p className="text-xs text-[#98ACD0]">
            Для просмотра и отправки SMS выполните вход администратора WebUI.
          </p>
        ) : list.length === 0 ? (
          <p className="text-xs text-[#98ACD0] py-2">Список сообщений пуст.</p>
        ) : (
          <div className="space-y-2.5">
            {list.map((sms) => (
              <div
                key={sms.index}
                className={`rounded-xl border p-3 space-y-1.5 ${
                  sms.unread
                    ? 'border-[#22D3EE]/60 bg-[#172C57]/75'
                    : 'border-[#283768] bg-[#1A254D]/55'
                }`}
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-semibold font-mono-code text-white">
                      {sms.phone || 'Без номера'}
                    </span>
                    {sms.unread && (
                      <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-[#22D3EE] text-[#060A1F]">
                        Новое
                      </span>
                    )}
                  </div>
                  <span className="text-[11px] font-mono-code text-[#98ACD0]">{sms.date || '—'}</span>
                </div>
                <p className="text-sm text-[#E5EEFF] whitespace-pre-wrap break-words">{sms.content}</p>
                <div className="flex justify-end gap-2 pt-1">
                  {sms.unread && (
                    <button
                      type="button"
                      onClick={() => void markSmsRead(sms.index)}
                      className="px-2.5 py-1 rounded-lg text-xs text-[#22D3EE] hover:bg-[#22D3EE]/10 flex items-center gap-1"
                    >
                      <CheckCheck className="w-3.5 h-3.5" />
                      <span>Прочитано</span>
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => void deleteSms(sms.index)}
                    className="px-2.5 py-1 rounded-lg text-xs text-[#FF5F77] hover:bg-[#3B1824] flex items-center gap-1"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                    <span>Удалить</span>
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </InspectorCard>
    </div>
  );
};
