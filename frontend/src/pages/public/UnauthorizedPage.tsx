import { Box, Button, Typography } from '@mui/material';
import { Link } from 'react-router-dom';

export function UnauthorizedPage() {
  return (
    <Box sx={{ minHeight: '70vh', display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', p: 3, textAlign: 'center' }}>
      <Typography variant="h4" fontWeight={700} gutterBottom>Unauthorized</Typography>
      <Typography color="text.secondary" sx={{ mb: 3 }}>You don't have permission to access this page.</Typography>
      <Button component={Link} to="/" variant="contained">Go to my dashboard</Button>
    </Box>
  );
}
