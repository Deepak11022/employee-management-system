import { Box, Button, Typography } from '@mui/material';
import { Link } from 'react-router-dom';

export function NotFoundPage() {
  return (
    <Box sx={{ minHeight: '70vh', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', p: 3, textAlign: 'center' }}>
      <Typography variant="h1" fontWeight={800} color="primary.main">404</Typography>
      <Typography variant="h5" gutterBottom>Page not found</Typography>
      <Typography color="text.secondary" sx={{ mb: 3 }}>The page you're looking for doesn't exist.</Typography>
      <Button component={Link} to="/" variant="contained">Back home</Button>
    </Box>
  );
}
