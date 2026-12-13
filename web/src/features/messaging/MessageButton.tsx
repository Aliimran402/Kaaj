import { MessageCircle } from 'lucide-react';
import { useNavigate } from 'react-router';
import { Button, ErrorAlert } from '../../components/ui';
import { useOpenConversation } from './api';

/** Opens (or starts) the chat about one application. Shown from the shortlist on, on both sides. */
export function MessageButton({
  applicationId,
  label,
  variant = 'primary',
  className = '',
}: {
  applicationId: string;
  label: string;
  variant?: 'primary' | 'secondary';
  className?: string;
}) {
  const open = useOpenConversation();
  const navigate = useNavigate();
  return (
    <span className={`inline-flex flex-col gap-2 ${className}`}>
      <Button
        variant={variant}
        loading={open.isPending}
        onClick={() => open.mutate(applicationId, { onSuccess: (conversation) => void navigate(`/messages/${conversation.id}`) })}
      >
        <MessageCircle aria-hidden className="size-4" />
        {label}
      </Button>
      <ErrorAlert error={open.error} />
    </span>
  );
}
