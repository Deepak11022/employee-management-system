import { Box, CircularProgress, Typography } from '@mui/material';

export function Loading({ message = 'Loading…', fullHeight = false }: { message?: string; fullHeight?: boolean }) {
  return (
    <Box role="status" aria-live="polite" sx={{
      display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 2,
      minHeight: fullHeight ? '60vh' : 120, p: 3,
    }}>
      <CircularProgress size={28} />
      <Typography color="text.secondary">{message}</Typography>
    </Box>
  );
}
