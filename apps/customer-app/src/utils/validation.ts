export function validateEmail(email: string): string | null {
  const trimmed = email.trim();
  if (!trimmed) {
    return 'Email is required';
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
    return 'Enter a valid email address';
  }
  return null;
}

export function validatePassword(password: string, isRegistration: boolean): string | null {
  if (!password) {
    return 'Password is required';
  }
  if (isRegistration && password.length < 8) {
    return 'Password must be at least 8 characters';
  }
  return null;
}

export function validateCoordinatePair(latText: string, lonText: string): {
  valid: boolean;
  latitude?: number;
  longitude?: number;
  error?: string;
} {
  const lat = Number(latText);
  const lon = Number(lonText);
  if (Number.isNaN(lat) || Number.isNaN(lon) || !latText.trim() || !lonText.trim()) {
    return { valid: false, error: 'Latitude and longitude must be valid numbers' };
  }
  if (lat < -90 || lat > 90) {
    return { valid: false, error: 'Latitude must be between -90 and 90' };
  }
  if (lon < -180 || lon > 180) {
    return { valid: false, error: 'Longitude must be between -180 and 180' };
  }
  return { valid: true, latitude: lat, longitude: lon };
}

export function validateAddressForm(name: string, address: string): {
  nameError: string | null;
  addressError: string | null;
} {
  const nameTrimmed = name.trim();
  const addressTrimmed = address.trim();
  return {
    nameError: !nameTrimmed
      ? 'Destination label is required (e.g. Home, Office)'
      : nameTrimmed.length > 120
      ? 'Label must be at most 120 characters'
      : null,
    addressError: !addressTrimmed
      ? 'Street or society address is required'
      : addressTrimmed.length > 500
      ? 'Address must be at most 500 characters'
      : null,
  };
}
