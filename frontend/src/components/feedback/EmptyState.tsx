import { Box, Typography } from '@mui/material';
import { ReactNode } from 'react';

export function EmptyState({ title = 'Nothing here yet', message, action }: { title?: string; message?: string; action?: ReactNode }) {
  return (
    <Box sx={{ textAlign: 'center', py: 6, px: 3 }}>
      <Typography variant="h6" gutterBottom>{title}</Typography>
      {message && <Typography color="text.secondary" sx={{ mb: 2 }}>{message}</Typography>}
      {action}
    </Box>
  );
}
