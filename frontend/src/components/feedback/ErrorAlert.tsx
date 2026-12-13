import { Alert, AlertTitle } from '@mui/material';

export function ErrorAlert({ message, title = 'Something went wrong' }: { message: string; title?: string }) {
  return <Alert severity="error" sx={{ my: 2 }}><AlertTitle>{title}</AlertTitle>{message}</Alert>;
}
